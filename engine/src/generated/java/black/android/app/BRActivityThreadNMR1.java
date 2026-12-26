package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadNMR1 {
  public static ActivityThreadNMR1Static getWithException() {
    return CloneReflection.create(ActivityThreadNMR1Static.class, null, true);
  }

  public static ActivityThreadNMR1Static get() {
    return CloneReflection.create(ActivityThreadNMR1Static.class, null, false);
  }

  public static ActivityThreadNMR1Context getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadNMR1Context.class, caller, true);
  }

  public static ActivityThreadNMR1Context get(final Object caller) {
    return CloneReflection.create(ActivityThreadNMR1Context.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadNMR1Context.class);
  }
}
