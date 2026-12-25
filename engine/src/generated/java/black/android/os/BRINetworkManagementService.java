package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRINetworkManagementService {
  public static INetworkManagementServiceStatic getWithException() {
    return CloneReflection.create(INetworkManagementServiceStatic.class, null, true);
  }

  public static INetworkManagementServiceStatic get() {
    return CloneReflection.create(INetworkManagementServiceStatic.class, null, false);
  }

  public static INetworkManagementServiceContext getWithException(final Object caller) {
    return CloneReflection.create(INetworkManagementServiceContext.class, caller, true);
  }

  public static INetworkManagementServiceContext get(final Object caller) {
    return CloneReflection.create(INetworkManagementServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(INetworkManagementServiceContext.class);
  }
}
