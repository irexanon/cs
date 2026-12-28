package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRMessage {
  public static MessageStatic getWithException() {
    return CloneReflection.create(MessageStatic.class, null, true);
  }

  public static MessageStatic get() {
    return CloneReflection.create(MessageStatic.class, null, false);
  }

  public static MessageContext getWithException(final Object caller) {
    return CloneReflection.create(MessageContext.class, caller, true);
  }

  public static MessageContext get(final Object caller) {
    return CloneReflection.create(MessageContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(MessageContext.class);
  }
}
