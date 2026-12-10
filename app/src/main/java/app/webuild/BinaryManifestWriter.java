package app.webuild;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Minimal Android binary XML writer for a resource-free, standalone application manifest. */
final class BinaryManifestWriter {
    private static final String ANDROID="http://schemas.android.com/apk/res/android";
    private static final int NO_INDEX=0xffffffff;
    private static final int TYPE_STRING=3, TYPE_INT=0x10, TYPE_BOOL=0x12;
    private final ArrayList<String> strings=new ArrayList<>();
    private final HashMap<String,Integer> indices=new HashMap<>();
    private final ByteArrayOutputStream body=new ByteArrayOutputStream();

    static byte[] create(LocalApkBuilder.Config c) throws IOException {
        BinaryManifestWriter w=new BinaryManifestWriter();
        int android=w.s(ANDROID);
        w.ns(true,"android",android);
        w.start("manifest", attr(null,"package",c.packageName,TYPE_STRING,0),
                attr(null,"versionCode",null,TYPE_INT,c.versionCode),
                attr(null,"versionName",c.versionName,TYPE_STRING,0));
        w.start("uses-sdk", attr(ANDROID,"minSdkVersion",null,TYPE_INT,c.minSdk),
                attr(ANDROID,"targetSdkVersion",null,TYPE_INT,c.targetSdk));
        w.end("uses-sdk");
        w.start("uses-permission",attr(ANDROID,"name","android.permission.INTERNET",TYPE_STRING,0));
        w.end("uses-permission");
        w.start("application",
                attr(ANDROID,"label",c.appName,TYPE_STRING,0),
                attr(ANDROID,"allowBackup",null,TYPE_BOOL,0));
        w.start("activity",
                attr(ANDROID,"name",".MainActivity",TYPE_STRING,0),
                attr(ANDROID,"exported",null,TYPE_BOOL,1));
        w.start("intent-filter");
        w.start("action",attr(ANDROID,"name","android.intent.action.MAIN",TYPE_STRING,0)); w.end("action");
        w.start("category",attr(ANDROID,"name","android.intent.category.LAUNCHER",TYPE_STRING,0)); w.end("category");
        w.end("intent-filter"); w.end("activity"); w.end("application"); w.end("manifest");
        w.ns(false,"android",android);

        byte[] pool=w.stringPool();
        byte[] nodes=w.body.toByteArray();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        u16(out,0x0003);u16(out,8);u32(out,8L+pool.length+nodes.length);
        out.write(pool);out.write(nodes);
        return out.toByteArray();
    }

    private static final class A {
        String ns,name,value; int type,data;
        A(String ns,String name,String value,int type,int data){this.ns=ns;this.name=name;this.value=value;this.type=type;this.data=data;}
    }
    private static A attr(String ns,String name,String value,int type,int data){return new A(ns,name,value,type,data);}
    private int s(String value) {
        Integer old=indices.get(value); if(old!=null)return old;
        int n=strings.size();strings.add(value);indices.put(value,n);return n;
    }
    private void ns(boolean start,String prefix,int uri) throws IOException {
        int p=s(prefix);
        node(start?0x0100:0x0101,24,o->{u32(o,NO_INDEX);u32(o,p);u32(o,uri);});
    }
    private void start(String name,A... attrs) throws IOException {
        int nameIndex=s(name);
        ArrayList<A> list=new ArrayList<>(Arrays.asList(attrs));
        int[] ns=new int[list.size()], names=new int[list.size()], values=new int[list.size()];
        for(int i=0;i<list.size();i++){
            A a=list.get(i);ns[i]=a.ns==null?NO_INDEX:s(a.ns);names[i]=s(a.name);
            values[i]=a.value==null?NO_INDEX:s(a.value);
        }
        node(0x0102,36+list.size()*20,o->{
            u32(o,NO_INDEX);u32(o,NO_INDEX);u32(o,NO_INDEX);u32(o,nameIndex);
            u16(o,20);u16(o,20);u16(o,list.size());u16(o,0);u16(o,0);u16(o,0);
            for(int i=0;i<list.size();i++){
                A a=list.get(i);u32(o,ns[i]);u32(o,names[i]);u32(o,values[i]);
                u16(o,8);o.write(0);o.write(a.type);u32(o,a.type==TYPE_STRING?values[i]:a.data);
            }
        });
    }
    private void end(String name) throws IOException {
        int n=s(name);
        node(0x0103,24,o->{u32(o,NO_INDEX);u32(o,NO_INDEX);u32(o,NO_INDEX);u32(o,n);});
    }
    private interface ChunkWriter { void write(ByteArrayOutputStream out) throws IOException; }
    private void node(int type,int size,ChunkWriter writer) throws IOException {
        ByteArrayOutputStream chunk=new ByteArrayOutputStream();
        u16(chunk,type);u16(chunk,16);u32(chunk,size);u32(chunk,1);u32(chunk,NO_INDEX);
        writer.write(chunk);
        if(chunk.size()!=size)throw new IOException("Invalid binary XML node size");
        body.write(chunk.toByteArray());
    }
    private byte[] stringPool() throws IOException {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        int[] offsets=new int[strings.size()];
        for(int i=0;i<strings.size();i++){
            offsets[i]=data.size();byte[] b=strings.get(i).getBytes(StandardCharsets.UTF_8);
            len8(data,strings.get(i).length());len8(data,b.length);data.write(b);data.write(0);
        }
        while((data.size()&3)!=0)data.write(0);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        int header=28, start=header+strings.size()*4;
        u16(out,1);u16(out,header);u32(out,start+data.size());u32(out,strings.size());u32(out,0);
        u32(out,0x100);u32(out,start);u32(out,0);
        for(int off:offsets)u32(out,off);
        out.write(data.toByteArray());
        return out.toByteArray();
    }
    private static void len8(ByteArrayOutputStream o,int n){if(n>127){o.write((n>>8)|0x80);o.write(n&255);}else o.write(n);}
    private static void u16(ByteArrayOutputStream o,int v){o.write(v&255);o.write((v>>>8)&255);}
    private static void u32(ByteArrayOutputStream o,long v){o.write((int)v&255);o.write((int)(v>>>8)&255);o.write((int)(v>>>16)&255);o.write((int)(v>>>24)&255);}
}
