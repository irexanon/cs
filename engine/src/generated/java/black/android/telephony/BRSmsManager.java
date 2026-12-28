package black.android.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSmsManager {
  public static SmsManagerStatic getWithException() {
    return CloneReflection.create(SmsManagerStatic.class, null, true);
  }

  public static SmsManagerStatic get() {
    return CloneReflection.create(SmsManagerStatic.class, null, false);
  }

  public static SmsManagerContext getWithException(final Object caller) {
    return CloneReflection.create(SmsManagerContext.class, caller, true);
  }

  public static SmsManagerContext get(final Object caller) {
    return CloneReflection.create(SmsManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SmsManagerContext.class);
  }
}
