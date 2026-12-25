package black.com.android.internal.telephony;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Integer;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("com.android.internal.telephony.PhoneConstants")
public interface PhoneConstantsMtkStatic {
  @BFieldSetNotProcess
  void _set_GEMINI_SIM_NUM(final Object value);

  @BFieldCheckNotProcess
  Field _check_GEMINI_SIM_NUM();

  @BFieldNotProcess
  Integer GEMINI_SIM_NUM();
}
