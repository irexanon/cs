package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSigningInfo {
  public static SigningInfoStatic getWithException() {
    return CloneReflection.create(SigningInfoStatic.class, null, true);
  }

  public static SigningInfoStatic get() {
    return CloneReflection.create(SigningInfoStatic.class, null, false);
  }

  public static SigningInfoContext getWithException(final Object caller) {
    return CloneReflection.create(SigningInfoContext.class, caller, true);
  }

  public static SigningInfoContext get(final Object caller) {
    return CloneReflection.create(SigningInfoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SigningInfoContext.class);
  }
}
