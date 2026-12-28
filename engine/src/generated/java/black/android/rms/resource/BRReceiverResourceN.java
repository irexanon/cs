package black.android.rms.resource;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRReceiverResourceN {
  public static ReceiverResourceNStatic getWithException() {
    return CloneReflection.create(ReceiverResourceNStatic.class, null, true);
  }

  public static ReceiverResourceNStatic get() {
    return CloneReflection.create(ReceiverResourceNStatic.class, null, false);
  }

  public static ReceiverResourceNContext getWithException(final Object caller) {
    return CloneReflection.create(ReceiverResourceNContext.class, caller, true);
  }

  public static ReceiverResourceNContext get(final Object caller) {
    return CloneReflection.create(ReceiverResourceNContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ReceiverResourceNContext.class);
  }
}
