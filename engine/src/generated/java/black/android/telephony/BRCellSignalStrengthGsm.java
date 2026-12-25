package black.android.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRCellSignalStrengthGsm {
  public static CellSignalStrengthGsmStatic getWithException() {
    return CloneReflection.create(CellSignalStrengthGsmStatic.class, null, true);
  }

  public static CellSignalStrengthGsmStatic get() {
    return CloneReflection.create(CellSignalStrengthGsmStatic.class, null, false);
  }

  public static CellSignalStrengthGsmContext getWithException(final Object caller) {
    return CloneReflection.create(CellSignalStrengthGsmContext.class, caller, true);
  }

  public static CellSignalStrengthGsmContext get(final Object caller) {
    return CloneReflection.create(CellSignalStrengthGsmContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(CellSignalStrengthGsmContext.class);
  }
}
