package black.com.android.internal.policy;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPhoneWindow {
  public static PhoneWindowStatic getWithException() {
    return CloneReflection.create(PhoneWindowStatic.class, null, true);
  }

  public static PhoneWindowStatic get() {
    return CloneReflection.create(PhoneWindowStatic.class, null, false);
  }

  public static PhoneWindowContext getWithException(final Object caller) {
    return CloneReflection.create(PhoneWindowContext.class, caller, true);
  }

  public static PhoneWindowContext get(final Object caller) {
    return CloneReflection.create(PhoneWindowContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PhoneWindowContext.class);
  }
}
