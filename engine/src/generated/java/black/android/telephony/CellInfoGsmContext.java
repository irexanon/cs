package black.android.telephony;

import android.telephony.CellIdentityGsm;
import android.telephony.CellSignalStrengthGsm;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.telephony.CellInfoGsm")
public interface CellInfoGsmContext {
  @BFieldSetNotProcess
  void _set_mCellIdentityGsm(final Object value);

  @BFieldCheckNotProcess
  Field _check_mCellIdentityGsm();

  @BFieldNotProcess
  CellIdentityGsm mCellIdentityGsm();

  @BFieldSetNotProcess
  void _set_mCellSignalStrengthGsm(final Object value);

  @BFieldCheckNotProcess
  Field _check_mCellSignalStrengthGsm();

  @BFieldNotProcess
  CellSignalStrengthGsm mCellSignalStrengthGsm();
}
