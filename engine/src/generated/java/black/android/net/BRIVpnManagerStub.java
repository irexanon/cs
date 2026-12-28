package black.android.net;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIVpnManagerStub {
  public static IVpnManagerStubStatic getWithException() {
    return CloneReflection.create(IVpnManagerStubStatic.class, null, true);
  }

  public static IVpnManagerStubStatic get() {
    return CloneReflection.create(IVpnManagerStubStatic.class, null, false);
  }

  public static IVpnManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IVpnManagerStubContext.class, caller, true);
  }

  public static IVpnManagerStubContext get(final Object caller) {
    return CloneReflection.create(IVpnManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IVpnManagerStubContext.class);
  }
}
