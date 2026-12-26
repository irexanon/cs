package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIPhoneSubInfo {
  public static IPhoneSubInfoStatic getWithException() {
    return CloneReflection.create(IPhoneSubInfoStatic.class, null, true);
  }

  public static IPhoneSubInfoStatic get() {
    return CloneReflection.create(IPhoneSubInfoStatic.class, null, false);
  }

  public static IPhoneSubInfoContext getWithException(final Object caller) {
    return CloneReflection.create(IPhoneSubInfoContext.class, caller, true);
  }

  public static IPhoneSubInfoContext get(final Object caller) {
    return CloneReflection.create(IPhoneSubInfoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IPhoneSubInfoContext.class);
  }
}
