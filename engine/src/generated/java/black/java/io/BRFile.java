package black.java.io;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRFile {
  public static FileStatic getWithException() {
    return CloneReflection.create(FileStatic.class, null, true);
  }

  public static FileStatic get() {
    return CloneReflection.create(FileStatic.class, null, false);
  }

  public static FileContext getWithException(final Object caller) {
    return CloneReflection.create(FileContext.class, caller, true);
  }

  public static FileContext get(final Object caller) {
    return CloneReflection.create(FileContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(FileContext.class);
  }
}
