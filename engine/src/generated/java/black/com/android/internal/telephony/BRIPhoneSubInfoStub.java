package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIPhoneSubInfoStub {
  public static IPhoneSubInfoStubStatic getWithException() {
    return CloneReflection.create(IPhoneSubInfoStubStatic.class, null, true);
  }

  public static IPhoneSubInfoStubStatic get() {
    return CloneReflection.create(IPhoneSubInfoStubStatic.class, null, false);
  }

  public static IPhoneSubInfoStubContext getWithException(final Object caller) {
    return CloneReflection.create(IPhoneSubInfoStubContext.class, caller, true);
  }

  public static IPhoneSubInfoStubContext get(final Object caller) {
    return CloneReflection.create(IPhoneSubInfoStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IPhoneSubInfoStubContext.class);
  }
}
