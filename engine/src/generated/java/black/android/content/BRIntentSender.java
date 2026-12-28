package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIntentSender {
  public static IntentSenderStatic getWithException() {
    return CloneReflection.create(IntentSenderStatic.class, null, true);
  }

  public static IntentSenderStatic get() {
    return CloneReflection.create(IntentSenderStatic.class, null, false);
  }

  public static IntentSenderContext getWithException(final Object caller) {
    return CloneReflection.create(IntentSenderContext.class, caller, true);
  }

  public static IntentSenderContext get(final Object caller) {
    return CloneReflection.create(IntentSenderContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IntentSenderContext.class);
  }
}
