package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRAttributionSourceState {
  public static AttributionSourceStateStatic getWithException() {
    return CloneReflection.create(AttributionSourceStateStatic.class, null, true);
  }

  public static AttributionSourceStateStatic get() {
    return CloneReflection.create(AttributionSourceStateStatic.class, null, false);
  }

  public static AttributionSourceStateContext getWithException(final Object caller) {
    return CloneReflection.create(AttributionSourceStateContext.class, caller, true);
  }

  public static AttributionSourceStateContext get(final Object caller) {
    return CloneReflection.create(AttributionSourceStateContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(AttributionSourceStateContext.class);
  }
}
