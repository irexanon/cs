package black.android.app.admin;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIDevicePolicyManagerStub {
  public static IDevicePolicyManagerStubStatic getWithException() {
    return CloneReflection.create(IDevicePolicyManagerStubStatic.class, null, true);
  }

  public static IDevicePolicyManagerStubStatic get() {
    return CloneReflection.create(IDevicePolicyManagerStubStatic.class, null, false);
  }

  public static IDevicePolicyManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IDevicePolicyManagerStubContext.class, caller, true);
  }

  public static IDevicePolicyManagerStubContext get(final Object caller) {
    return CloneReflection.create(IDevicePolicyManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IDevicePolicyManagerStubContext.class);
  }
}
