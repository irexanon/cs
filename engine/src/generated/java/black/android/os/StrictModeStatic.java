package black.android.os;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Integer;
import java.lang.Object;
import java.lang.Void;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.os.StrictMode")
public interface StrictModeStatic {
  @BMethodCheckNotProcess
  Method _check_disableDeathOnFileUriExposure();

  Void disableDeathOnFileUriExposure();

  @BFieldSetNotProcess
  void _set_DETECT_VM_FILE_URI_EXPOSURE(final Object value);

  @BFieldCheckNotProcess
  Field _check_DETECT_VM_FILE_URI_EXPOSURE();

  @BFieldNotProcess
  Integer DETECT_VM_FILE_URI_EXPOSURE();

  @BFieldSetNotProcess
  void _set_PENALTY_DEATH_ON_FILE_URI_EXPOSURE(final Object value);

  @BFieldCheckNotProcess
  Field _check_PENALTY_DEATH_ON_FILE_URI_EXPOSURE();

  @BFieldNotProcess
  Integer PENALTY_DEATH_ON_FILE_URI_EXPOSURE();

  @BFieldSetNotProcess
  void _set_sVmPolicyMask(final Object value);

  @BFieldCheckNotProcess
  Field _check_sVmPolicyMask();

  @BFieldNotProcess
  Integer sVmPolicyMask();
}
