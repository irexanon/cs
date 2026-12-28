package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRMemoryFile {
  public static MemoryFileStatic getWithException() {
    return CloneReflection.create(MemoryFileStatic.class, null, true);
  }

  public static MemoryFileStatic get() {
    return CloneReflection.create(MemoryFileStatic.class, null, false);
  }

  public static MemoryFileContext getWithException(final Object caller) {
    return CloneReflection.create(MemoryFileContext.class, caller, true);
  }

  public static MemoryFileContext get(final Object caller) {
    return CloneReflection.create(MemoryFileContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(MemoryFileContext.class);
  }
}
