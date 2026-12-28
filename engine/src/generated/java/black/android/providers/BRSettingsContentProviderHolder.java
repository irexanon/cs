package black.android.providers;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSettingsContentProviderHolder {
  public static SettingsContentProviderHolderStatic getWithException() {
    return CloneReflection.create(SettingsContentProviderHolderStatic.class, null, true);
  }

  public static SettingsContentProviderHolderStatic get() {
    return CloneReflection.create(SettingsContentProviderHolderStatic.class, null, false);
  }

  public static SettingsContentProviderHolderContext getWithException(final Object caller) {
    return CloneReflection.create(SettingsContentProviderHolderContext.class, caller, true);
  }

  public static SettingsContentProviderHolderContext get(final Object caller) {
    return CloneReflection.create(SettingsContentProviderHolderContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SettingsContentProviderHolderContext.class);
  }
}
