package black.com.android.internal.telecom;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRITelecomServiceStub {
  public static ITelecomServiceStubStatic getWithException() {
    return CloneReflection.create(ITelecomServiceStubStatic.class, null, true);
  }

  public static ITelecomServiceStubStatic get() {
    return CloneReflection.create(ITelecomServiceStubStatic.class, null, false);
  }

  public static ITelecomServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(ITelecomServiceStubContext.class, caller, true);
  }

  public static ITelecomServiceStubContext get(final Object caller) {
    return CloneReflection.create(ITelecomServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ITelecomServiceStubContext.class);
  }
}
