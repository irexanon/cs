package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRProcess {
  public static ProcessStatic getWithException() {
    return CloneReflection.create(ProcessStatic.class, null, true);
  }

  public static ProcessStatic get() {
    return CloneReflection.create(ProcessStatic.class, null, false);
  }

  public static ProcessContext getWithException(final Object caller) {
    return CloneReflection.create(ProcessContext.class, caller, true);
  }

  public static ProcessContext get(final Object caller) {
    return CloneReflection.create(ProcessContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ProcessContext.class);
  }
}
