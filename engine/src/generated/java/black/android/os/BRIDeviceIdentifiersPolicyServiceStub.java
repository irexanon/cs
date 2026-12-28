package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIDeviceIdentifiersPolicyServiceStub {
  public static IDeviceIdentifiersPolicyServiceStubStatic getWithException() {
    return CloneReflection.create(IDeviceIdentifiersPolicyServiceStubStatic.class, null, true);
  }

  public static IDeviceIdentifiersPolicyServiceStubStatic get() {
    return CloneReflection.create(IDeviceIdentifiersPolicyServiceStubStatic.class, null, false);
  }

  public static IDeviceIdentifiersPolicyServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IDeviceIdentifiersPolicyServiceStubContext.class, caller, true);
  }

  public static IDeviceIdentifiersPolicyServiceStubContext get(final Object caller) {
    return CloneReflection.create(IDeviceIdentifiersPolicyServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IDeviceIdentifiersPolicyServiceStubContext.class);
  }
}
