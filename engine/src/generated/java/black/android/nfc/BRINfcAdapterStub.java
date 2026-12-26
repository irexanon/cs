package black.android.nfc;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRINfcAdapterStub {
  public static INfcAdapterStubStatic getWithException() {
    return CloneReflection.create(INfcAdapterStubStatic.class, null, true);
  }

  public static INfcAdapterStubStatic get() {
    return CloneReflection.create(INfcAdapterStubStatic.class, null, false);
  }

  public static INfcAdapterStubContext getWithException(final Object caller) {
    return CloneReflection.create(INfcAdapterStubContext.class, caller, true);
  }

  public static INfcAdapterStubContext get(final Object caller) {
    return CloneReflection.create(INfcAdapterStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(INfcAdapterStubContext.class);
  }
}
