package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPhoneConstantsMtk {
  public static PhoneConstantsMtkStatic getWithException() {
    return CloneReflection.create(PhoneConstantsMtkStatic.class, null, true);
  }

  public static PhoneConstantsMtkStatic get() {
    return CloneReflection.create(PhoneConstantsMtkStatic.class, null, false);
  }

  public static PhoneConstantsMtkContext getWithException(final Object caller) {
    return CloneReflection.create(PhoneConstantsMtkContext.class, caller, true);
  }

  public static PhoneConstantsMtkContext get(final Object caller) {
    return CloneReflection.create(PhoneConstantsMtkContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PhoneConstantsMtkContext.class);
  }
}
