package black.android.net.wifi;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIWifiManagerStub {
  public static IWifiManagerStubStatic getWithException() {
    return CloneReflection.create(IWifiManagerStubStatic.class, null, true);
  }

  public static IWifiManagerStubStatic get() {
    return CloneReflection.create(IWifiManagerStubStatic.class, null, false);
  }

  public static IWifiManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IWifiManagerStubContext.class, caller, true);
  }

  public static IWifiManagerStubContext get(final Object caller) {
    return CloneReflection.create(IWifiManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IWifiManagerStubContext.class);
  }
}
