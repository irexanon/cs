package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRBroadcastReceiverPendingResultM {
  public static BroadcastReceiverPendingResultMStatic getWithException() {
    return CloneReflection.create(BroadcastReceiverPendingResultMStatic.class, null, true);
  }

  public static BroadcastReceiverPendingResultMStatic get() {
    return CloneReflection.create(BroadcastReceiverPendingResultMStatic.class, null, false);
  }

  public static BroadcastReceiverPendingResultMContext getWithException(final Object caller) {
    return CloneReflection.create(BroadcastReceiverPendingResultMContext.class, caller, true);
  }

  public static BroadcastReceiverPendingResultMContext get(final Object caller) {
    return CloneReflection.create(BroadcastReceiverPendingResultMContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(BroadcastReceiverPendingResultMContext.class);
  }
}
