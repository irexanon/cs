package black.android.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRTelephonyManager {
  public static TelephonyManagerStatic getWithException() {
    return CloneReflection.create(TelephonyManagerStatic.class, null, true);
  }

  public static TelephonyManagerStatic get() {
    return CloneReflection.create(TelephonyManagerStatic.class, null, false);
  }

  public static TelephonyManagerContext getWithException(final Object caller) {
    return CloneReflection.create(TelephonyManagerContext.class, caller, true);
  }

  public static TelephonyManagerContext get(final Object caller) {
    return CloneReflection.create(TelephonyManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(TelephonyManagerContext.class);
  }
}
