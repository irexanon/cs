package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRHardwareRenderer {
  public static HardwareRendererStatic getWithException() {
    return CloneReflection.create(HardwareRendererStatic.class, null, true);
  }

  public static HardwareRendererStatic get() {
    return CloneReflection.create(HardwareRendererStatic.class, null, false);
  }

  public static HardwareRendererContext getWithException(final Object caller) {
    return CloneReflection.create(HardwareRendererContext.class, caller, true);
  }

  public static HardwareRendererContext get(final Object caller) {
    return CloneReflection.create(HardwareRendererContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(HardwareRendererContext.class);
  }
}
