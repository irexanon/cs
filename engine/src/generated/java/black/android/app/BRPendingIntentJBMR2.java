package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPendingIntentJBMR2 {
  public static PendingIntentJBMR2Static getWithException() {
    return CloneReflection.create(PendingIntentJBMR2Static.class, null, true);
  }

  public static PendingIntentJBMR2Static get() {
    return CloneReflection.create(PendingIntentJBMR2Static.class, null, false);
  }

  public static PendingIntentJBMR2Context getWithException(final Object caller) {
    return CloneReflection.create(PendingIntentJBMR2Context.class, caller, true);
  }

  public static PendingIntentJBMR2Context get(final Object caller) {
    return CloneReflection.create(PendingIntentJBMR2Context.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PendingIntentJBMR2Context.class);
  }
}
