package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRBroadcastReceiverPendingResult {
  public static BroadcastReceiverPendingResultStatic getWithException() {
    return CloneReflection.create(BroadcastReceiverPendingResultStatic.class, null, true);
  }

  public static BroadcastReceiverPendingResultStatic get() {
    return CloneReflection.create(BroadcastReceiverPendingResultStatic.class, null, false);
  }

  public static BroadcastReceiverPendingResultContext getWithException(final Object caller) {
    return CloneReflection.create(BroadcastReceiverPendingResultContext.class, caller, true);
  }

  public static BroadcastReceiverPendingResultContext get(final Object caller) {
    return CloneReflection.create(BroadcastReceiverPendingResultContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(BroadcastReceiverPendingResultContext.class);
  }
}
