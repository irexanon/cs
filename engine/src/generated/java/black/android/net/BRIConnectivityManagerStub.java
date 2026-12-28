package black.android.net;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIConnectivityManagerStub {
  public static IConnectivityManagerStubStatic getWithException() {
    return CloneReflection.create(IConnectivityManagerStubStatic.class, null, true);
  }

  public static IConnectivityManagerStubStatic get() {
    return CloneReflection.create(IConnectivityManagerStubStatic.class, null, false);
  }

  public static IConnectivityManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IConnectivityManagerStubContext.class, caller, true);
  }

  public static IConnectivityManagerStubContext get(final Object caller) {
    return CloneReflection.create(IConnectivityManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IConnectivityManagerStubContext.class);
  }
}
