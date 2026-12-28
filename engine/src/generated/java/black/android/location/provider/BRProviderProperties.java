package black.android.location.provider;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRProviderProperties {
  public static ProviderPropertiesStatic getWithException() {
    return CloneReflection.create(ProviderPropertiesStatic.class, null, true);
  }

  public static ProviderPropertiesStatic get() {
    return CloneReflection.create(ProviderPropertiesStatic.class, null, false);
  }

  public static ProviderPropertiesContext getWithException(final Object caller) {
    return CloneReflection.create(ProviderPropertiesContext.class, caller, true);
  }

  public static ProviderPropertiesContext get(final Object caller) {
    return CloneReflection.create(ProviderPropertiesContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ProviderPropertiesContext.class);
  }
}
