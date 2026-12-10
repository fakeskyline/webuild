package app.webuild;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Rewrites the UTF-8 Android binary XML string pool without changing string indices. */
final class BinaryManifest {
    private static int u16(byte[] b, int p) { return (b[p]&255) | ((b[p+1]&255)<<8); }
    private static long u32(byte[] b, int p) { return (b[p]&255L) | ((b[p+1]&255L)<<8) | ((b[p+2]&255L)<<16) | ((b[p+3]&255L)<<24); }
    private static void put16(ByteArrayOutputStream o, int v) { o.write(v&255); o.write((v>>>8)&255); }
    private static void put32(ByteArrayOutputStream o, long v) { o.write((int)v&255); o.write((int)(v>>>8)&255); o.write((int)(v>>>16)&255); o.write((int)(v>>>24)&255); }
    private static int[] length8(byte[] b, int p) {
        int a=b[p]&255; if ((a&128)==0) return new int[]{a,p+1};
        return new int[]{((a&127)<<8)|(b[p+1]&255),p+2};
    }
    private static int[] length16(byte[] b, int p) {
        int a=u16(b,p); if ((a&0x8000)==0) return new int[]{a,p+2};
        return new int[]{((a&0x7fff)<<16)|u16(b,p+2),p+4};
    }
    private static void writeLen8(ByteArrayOutputStream o, int n) {
        if (n>0x7f) { o.write(((n>>>8)&0x7f)|0x80); o.write(n&255); } else o.write(n);
    }
    private static void writeLen16(ByteArrayOutputStream o, int n) {
        if (n>0x7fff) { put16(o,((n>>>16)&0x7fff)|0x8000); put16(o,n&0xffff); } else put16(o,n);
    }
    static byte[] replaceResourcePackage(byte[] table, String packageName) throws IOException {
        if (packageName.length()>127) throw new IOException("Package ID is too long");
        if (table.length<12 || u16(table,0)!=2) return table;
        byte[] out=table.clone();
        for(int p=u16(out,2);p+8<=out.length;) {
            int type=u16(out,p), header=u16(out,p+2), size=(int)u32(out,p+4);
            if(size<8 || p+size>out.length) throw new IOException("Corrupt resources.arsc");
            if(type==0x0200 && header>=288 && p+header<=out.length) {
                int start=p+12;
                for(int i=0;i<256;i++) out[start+i]=0;
                byte[] name=packageName.getBytes(StandardCharsets.UTF_16LE);
                System.arraycopy(name,0,out,start,name.length);
            }
            p+=size;
        }
        return out;
    }

    static byte[] replace(byte[] xml, String packageName, String label) throws IOException {
        if (xml.length<8 || u16(xml,0)!=3) throw new IOException("Invalid AndroidManifest.xml");
        int pool=-1, poolSize=0;
        for (int p=8;p+8<=xml.length;) {
            int type=u16(xml,p), size=(int)u32(xml,p+4);
            if (size<8 || p+size>xml.length) throw new IOException("Corrupt manifest chunk");
            if (type==1) { pool=p; poolSize=size; break; }
            p+=size;
        }
        if (pool<0 || poolSize<28) throw new IOException("Manifest string pool not found");
        int header=u16(xml,pool+2), count=(int)u32(xml,pool+8), styles=(int)u32(xml,pool+12);
        int flags=(int)u32(xml,pool+16), stringsStart=(int)u32(xml,pool+20), stylesStart=(int)u32(xml,pool+24);
        if (styles!=0) throw new IOException("Styled manifest string pools are not supported");
        boolean utf8=(flags&0x100)!=0;
        List<String> values=new ArrayList<>();
        for (int i=0;i<count;i++) {
            int off=(int)u32(xml,pool+header+i*4), pos=pool+stringsStart+off;
            String value;
            if (utf8) {
                int[] a=length8(xml,pos); int[] c=length8(xml,a[1]);
                value=new String(xml,c[1],c[0],StandardCharsets.UTF_8);
            } else {
                int[] a=length16(xml,pos);
                value=new String(xml,a[1],a[0],StandardCharsets.UTF_16LE);
            }
            if ("app.webuild.template".equals(value)) value=packageName;
            if ("Website".equals(value)) value=label;
            values.add(value);
        }
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        int[] offsets=new int[count];
        for (int i=0;i<count;i++) {
            offsets[i]=data.size(); String s=values.get(i);
            if (utf8) {
                byte[] bytes=s.getBytes(StandardCharsets.UTF_8);
                writeLen8(data,s.length()); writeLen8(data,bytes.length); data.write(bytes,0,bytes.length); data.write(0);
            } else {
                byte[] bytes=s.getBytes(StandardCharsets.UTF_16LE);
                writeLen16(data,s.length()); data.write(bytes,0,bytes.length); put16(data,0);
            }
        }
        ByteArrayOutputStream chunk=new ByteArrayOutputStream();
        put16(chunk,1); put16(chunk,header); put32(chunk,header+count*4L+data.size());
        put32(chunk,count); put32(chunk,0); put32(chunk,flags); put32(chunk,header+count*4L); put32(chunk,0);
        for (int off:offsets) put32(chunk,off);
        byte[] encoded=data.toByteArray(); chunk.write(encoded,0,encoded.length);
        byte[] newPool=chunk.toByteArray();
        ByteArrayOutputStream result=new ByteArrayOutputStream(xml.length+newPool.length-poolSize);
        result.write(xml,0,pool); result.write(newPool,0,newPool.length);
        result.write(xml,pool+poolSize,xml.length-pool-poolSize);
        byte[] out=result.toByteArray();
        out[4]=(byte)out.length; out[5]=(byte)(out.length>>>8); out[6]=(byte)(out.length>>>16); out[7]=(byte)(out.length>>>24);
        return out;
    }
}