package black.android.app.admin;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIDevicePolicyManager {
  public static IDevicePolicyManagerStatic getWithException() {
    return CloneReflection.create(IDevicePolicyManagerStatic.class, null, true);
  }

  public static IDevicePolicyManagerStatic get() {
    return CloneReflection.create(IDevicePolicyManagerStatic.class, null, false);
  }

  public static IDevicePolicyManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IDevicePolicyManagerContext.class, caller, true);
  }

  public static IDevicePolicyManagerContext get(final Object caller) {
    return CloneReflection.create(IDevicePolicyManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IDevicePolicyManagerContext.class);
  }
}
