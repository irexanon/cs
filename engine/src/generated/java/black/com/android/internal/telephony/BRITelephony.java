package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRITelephony {
  public static ITelephonyStatic getWithException() {
    return CloneReflection.create(ITelephonyStatic.class, null, true);
  }

  public static ITelephonyStatic get() {
    return CloneReflection.create(ITelephonyStatic.class, null, false);
  }

  public static ITelephonyContext getWithException(final Object caller) {
    return CloneReflection.create(ITelephonyContext.class, caller, true);
  }

  public static ITelephonyContext get(final Object caller) {
    return CloneReflection.create(ITelephonyContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ITelephonyContext.class);
  }
}
