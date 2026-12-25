package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIDeviceIdentifiersPolicyService {
  public static IDeviceIdentifiersPolicyServiceStatic getWithException() {
    return CloneReflection.create(IDeviceIdentifiersPolicyServiceStatic.class, null, true);
  }

  public static IDeviceIdentifiersPolicyServiceStatic get() {
    return CloneReflection.create(IDeviceIdentifiersPolicyServiceStatic.class, null, false);
  }

  public static IDeviceIdentifiersPolicyServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IDeviceIdentifiersPolicyServiceContext.class, caller, true);
  }

  public static IDeviceIdentifiersPolicyServiceContext get(final Object caller) {
    return CloneReflection.create(IDeviceIdentifiersPolicyServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IDeviceIdentifiersPolicyServiceContext.class);
  }
}
