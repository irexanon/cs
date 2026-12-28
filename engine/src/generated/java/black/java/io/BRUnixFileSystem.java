package black.java.io;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRUnixFileSystem {
  public static UnixFileSystemStatic getWithException() {
    return CloneReflection.create(UnixFileSystemStatic.class, null, true);
  }

  public static UnixFileSystemStatic get() {
    return CloneReflection.create(UnixFileSystemStatic.class, null, false);
  }

  public static UnixFileSystemContext getWithException(final Object caller) {
    return CloneReflection.create(UnixFileSystemContext.class, caller, true);
  }

  public static UnixFileSystemContext get(final Object caller) {
    return CloneReflection.create(UnixFileSystemContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(UnixFileSystemContext.class);
  }
}
