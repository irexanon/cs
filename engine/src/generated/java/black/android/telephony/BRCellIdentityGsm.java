package black.android.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRCellIdentityGsm {
  public static CellIdentityGsmStatic getWithException() {
    return CloneReflection.create(CellIdentityGsmStatic.class, null, true);
  }

  public static CellIdentityGsmStatic get() {
    return CloneReflection.create(CellIdentityGsmStatic.class, null, false);
  }

  public static CellIdentityGsmContext getWithException(final Object caller) {
    return CloneReflection.create(CellIdentityGsmContext.class, caller, true);
  }

  public static CellIdentityGsmContext get(final Object caller) {
    return CloneReflection.create(CellIdentityGsmContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(CellIdentityGsmContext.class);
  }
}
