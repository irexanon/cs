package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRBroadcastReceiver {
  public static BroadcastReceiverStatic getWithException() {
    return CloneReflection.create(BroadcastReceiverStatic.class, null, true);
  }

  public static BroadcastReceiverStatic get() {
    return CloneReflection.create(BroadcastReceiverStatic.class, null, false);
  }

  public static BroadcastReceiverContext getWithException(final Object caller) {
    return CloneReflection.create(BroadcastReceiverContext.class, caller, true);
  }

  public static BroadcastReceiverContext get(final Object caller) {
    return CloneReflection.create(BroadcastReceiverContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(BroadcastReceiverContext.class);
  }
}
