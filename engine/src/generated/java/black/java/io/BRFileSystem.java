package black.java.io;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRFileSystem {
  public static FileSystemStatic getWithException() {
    return CloneReflection.create(FileSystemStatic.class, null, true);
  }

  public static FileSystemStatic get() {
    return CloneReflection.create(FileSystemStatic.class, null, false);
  }

  public static FileSystemContext getWithException(final Object caller) {
    return CloneReflection.create(FileSystemContext.class, caller, true);
  }

  public static FileSystemContext get(final Object caller) {
    return CloneReflection.create(FileSystemContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(FileSystemContext.class);
  }
}
