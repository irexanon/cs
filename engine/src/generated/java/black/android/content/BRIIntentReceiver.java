package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIIntentReceiver {
  public static IIntentReceiverStatic getWithException() {
    return CloneReflection.create(IIntentReceiverStatic.class, null, true);
  }

  public static IIntentReceiverStatic get() {
    return CloneReflection.create(IIntentReceiverStatic.class, null, false);
  }

  public static IIntentReceiverContext getWithException(final Object caller) {
    return CloneReflection.create(IIntentReceiverContext.class, caller, true);
  }

  public static IIntentReceiverContext get(final Object caller) {
    return CloneReflection.create(IIntentReceiverContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IIntentReceiverContext.class);
  }
}
