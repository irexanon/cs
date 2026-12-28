package black.com.android.internal.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRReferrerIntent {
  public static ReferrerIntentStatic getWithException() {
    return CloneReflection.create(ReferrerIntentStatic.class, null, true);
  }

  public static ReferrerIntentStatic get() {
    return CloneReflection.create(ReferrerIntentStatic.class, null, false);
  }

  public static ReferrerIntentContext getWithException(final Object caller) {
    return CloneReflection.create(ReferrerIntentContext.class, caller, true);
  }

  public static ReferrerIntentContext get(final Object caller) {
    return CloneReflection.create(ReferrerIntentContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ReferrerIntentContext.class);
  }
}
