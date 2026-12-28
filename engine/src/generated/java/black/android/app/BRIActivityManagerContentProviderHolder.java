package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIActivityManagerContentProviderHolder {
  public static IActivityManagerContentProviderHolderStatic getWithException() {
    return CloneReflection.create(IActivityManagerContentProviderHolderStatic.class, null, true);
  }

  public static IActivityManagerContentProviderHolderStatic get() {
    return CloneReflection.create(IActivityManagerContentProviderHolderStatic.class, null, false);
  }

  public static IActivityManagerContentProviderHolderContext getWithException(final Object caller) {
    return CloneReflection.create(IActivityManagerContentProviderHolderContext.class, caller, true);
  }

  public static IActivityManagerContentProviderHolderContext get(final Object caller) {
    return CloneReflection.create(IActivityManagerContentProviderHolderContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IActivityManagerContentProviderHolderContext.class);
  }
}
