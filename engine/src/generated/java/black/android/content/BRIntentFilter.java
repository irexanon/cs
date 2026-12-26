package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIntentFilter {
  public static IntentFilterStatic getWithException() {
    return CloneReflection.create(IntentFilterStatic.class, null, true);
  }

  public static IntentFilterStatic get() {
    return CloneReflection.create(IntentFilterStatic.class, null, false);
  }

  public static IntentFilterContext getWithException(final Object caller) {
    return CloneReflection.create(IntentFilterContext.class, caller, true);
  }

  public static IntentFilterContext get(final Object caller) {
    return CloneReflection.create(IntentFilterContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IntentFilterContext.class);
  }
}
