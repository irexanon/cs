package black.com.android.internal;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRRdrawable {
  public static RdrawableStatic getWithException() {
    return CloneReflection.create(RdrawableStatic.class, null, true);
  }

  public static RdrawableStatic get() {
    return CloneReflection.create(RdrawableStatic.class, null, false);
  }

  public static RdrawableContext getWithException(final Object caller) {
    return CloneReflection.create(RdrawableContext.class, caller, true);
  }

  public static RdrawableContext get(final Object caller) {
    return CloneReflection.create(RdrawableContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(RdrawableContext.class);
  }
}
