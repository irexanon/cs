package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRAttributionSource {
  public static AttributionSourceStatic getWithException() {
    return CloneReflection.create(AttributionSourceStatic.class, null, true);
  }

  public static AttributionSourceStatic get() {
    return CloneReflection.create(AttributionSourceStatic.class, null, false);
  }

  public static AttributionSourceContext getWithException(final Object caller) {
    return CloneReflection.create(AttributionSourceContext.class, caller, true);
  }

  public static AttributionSourceContext get(final Object caller) {
    return CloneReflection.create(AttributionSourceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(AttributionSourceContext.class);
  }
}
