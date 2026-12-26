package black.android.security.net.config;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNetworkSecurityConfigProvider {
  public static NetworkSecurityConfigProviderStatic getWithException() {
    return CloneReflection.create(NetworkSecurityConfigProviderStatic.class, null, true);
  }

  public static NetworkSecurityConfigProviderStatic get() {
    return CloneReflection.create(NetworkSecurityConfigProviderStatic.class, null, false);
  }

  public static NetworkSecurityConfigProviderContext getWithException(final Object caller) {
    return CloneReflection.create(NetworkSecurityConfigProviderContext.class, caller, true);
  }

  public static NetworkSecurityConfigProviderContext get(final Object caller) {
    return CloneReflection.create(NetworkSecurityConfigProviderContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NetworkSecurityConfigProviderContext.class);
  }
}
