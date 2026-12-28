package black.android.rms;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRHwSysResImplP {
  public static HwSysResImplPStatic getWithException() {
    return CloneReflection.create(HwSysResImplPStatic.class, null, true);
  }

  public static HwSysResImplPStatic get() {
    return CloneReflection.create(HwSysResImplPStatic.class, null, false);
  }

  public static HwSysResImplPContext getWithException(final Object caller) {
    return CloneReflection.create(HwSysResImplPContext.class, caller, true);
  }

  public static HwSysResImplPContext get(final Object caller) {
    return CloneReflection.create(HwSysResImplPContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(HwSysResImplPContext.class);
  }
}
