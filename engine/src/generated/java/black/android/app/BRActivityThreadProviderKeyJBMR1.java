package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadProviderKeyJBMR1 {
  public static ActivityThreadProviderKeyJBMR1Static getWithException() {
    return CloneReflection.create(ActivityThreadProviderKeyJBMR1Static.class, null, true);
  }

  public static ActivityThreadProviderKeyJBMR1Static get() {
    return CloneReflection.create(ActivityThreadProviderKeyJBMR1Static.class, null, false);
  }

  public static ActivityThreadProviderKeyJBMR1Context getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadProviderKeyJBMR1Context.class, caller, true);
  }

  public static ActivityThreadProviderKeyJBMR1Context get(final Object caller) {
    return CloneReflection.create(ActivityThreadProviderKeyJBMR1Context.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadProviderKeyJBMR1Context.class);
  }
}
