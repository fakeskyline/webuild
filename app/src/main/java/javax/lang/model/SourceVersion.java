package javax.lang.model;

/**
 * Android runtime compatibility shim for Eclipse ECJ 3.38.
 *
 * Android does not ship javax.lang.model.SourceVersion. ECJ probes for
 * RELEASE_12 during class initialization; without this enum that probe throws
 * NoClassDefFoundError and poisons ECJ's FileSystem class. Deliberately stop
 * at RELEASE_11 so ECJ's valueOf("RELEASE_12") probe falls back cleanly.
 *
 * This is a runtime shim. Do not add it to the generated application's
 * compilation classpath.
 */
public enum SourceVersion {
    RELEASE_0,
    RELEASE_1,
    RELEASE_2,
    RELEASE_3,
    RELEASE_4,
    RELEASE_5,
    RELEASE_6,
    RELEASE_7,
    RELEASE_8,
    RELEASE_9,
    RELEASE_10,
    RELEASE_11
}
