package black.android.rms.resource;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRReceiverResourceM {
  public static ReceiverResourceMStatic getWithException() {
    return CloneReflection.create(ReceiverResourceMStatic.class, null, true);
  }

  public static ReceiverResourceMStatic get() {
    return CloneReflection.create(ReceiverResourceMStatic.class, null, false);
  }

  public static ReceiverResourceMContext getWithException(final Object caller) {
    return CloneReflection.create(ReceiverResourceMContext.class, caller, true);
  }

  public static ReceiverResourceMContext get(final Object caller) {
    return CloneReflection.create(ReceiverResourceMContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ReceiverResourceMContext.class);
  }
}
