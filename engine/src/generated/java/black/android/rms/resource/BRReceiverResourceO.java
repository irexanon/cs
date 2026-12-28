package black.android.rms.resource;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRReceiverResourceO {
  public static ReceiverResourceOStatic getWithException() {
    return CloneReflection.create(ReceiverResourceOStatic.class, null, true);
  }

  public static ReceiverResourceOStatic get() {
    return CloneReflection.create(ReceiverResourceOStatic.class, null, false);
  }

  public static ReceiverResourceOContext getWithException(final Object caller) {
    return CloneReflection.create(ReceiverResourceOContext.class, caller, true);
  }

  public static ReceiverResourceOContext get(final Object caller) {
    return CloneReflection.create(ReceiverResourceOContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ReceiverResourceOContext.class);
  }
}
