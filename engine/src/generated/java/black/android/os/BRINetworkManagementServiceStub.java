package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRINetworkManagementServiceStub {
  public static INetworkManagementServiceStubStatic getWithException() {
    return CloneReflection.create(INetworkManagementServiceStubStatic.class, null, true);
  }

  public static INetworkManagementServiceStubStatic get() {
    return CloneReflection.create(INetworkManagementServiceStubStatic.class, null, false);
  }

  public static INetworkManagementServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(INetworkManagementServiceStubContext.class, caller, true);
  }

  public static INetworkManagementServiceStubContext get(final Object caller) {
    return CloneReflection.create(INetworkManagementServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(INetworkManagementServiceStubContext.class);
  }
}
