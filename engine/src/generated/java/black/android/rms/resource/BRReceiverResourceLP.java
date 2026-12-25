package black.android.rms.resource;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRReceiverResourceLP {
  public static ReceiverResourceLPStatic getWithException() {
    return CloneReflection.create(ReceiverResourceLPStatic.class, null, true);
  }

  public static ReceiverResourceLPStatic get() {
    return CloneReflection.create(ReceiverResourceLPStatic.class, null, false);
  }

  public static ReceiverResourceLPContext getWithException(final Object caller) {
    return CloneReflection.create(ReceiverResourceLPContext.class, caller, true);
  }

  public static ReceiverResourceLPContext get(final Object caller) {
    return CloneReflection.create(ReceiverResourceLPContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ReceiverResourceLPContext.class);
  }
}
