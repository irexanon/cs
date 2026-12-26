package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIActivityManagerContentProviderHolderMIUI {
  public static IActivityManagerContentProviderHolderMIUIStatic getWithException() {
    return CloneReflection.create(IActivityManagerContentProviderHolderMIUIStatic.class, null, true);
  }

  public static IActivityManagerContentProviderHolderMIUIStatic get() {
    return CloneReflection.create(IActivityManagerContentProviderHolderMIUIStatic.class, null, false);
  }

  public static IActivityManagerContentProviderHolderMIUIContext getWithException(
      final Object caller) {
    return CloneReflection.create(IActivityManagerContentProviderHolderMIUIContext.class, caller, true);
  }

  public static IActivityManagerContentProviderHolderMIUIContext get(final Object caller) {
    return CloneReflection.create(IActivityManagerContentProviderHolderMIUIContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IActivityManagerContentProviderHolderMIUIContext.class);
  }
}
