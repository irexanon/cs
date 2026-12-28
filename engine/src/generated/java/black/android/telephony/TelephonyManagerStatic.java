package black.android.telephony;

import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Boolean;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.telephony.TelephonyManager")
public interface TelephonyManagerStatic {
  @BMethodCheckNotProcess
  Method _check_getSubscriberInfoService();

  Object getSubscriberInfoService();

  @BFieldSetNotProcess
  void _set_sServiceHandleCacheEnabled(final Object value);

  @BFieldCheckNotProcess
  Field _check_sServiceHandleCacheEnabled();

  @BFieldNotProcess
  Boolean sServiceHandleCacheEnabled();

  @BFieldSetNotProcess
  void _set_sIPhoneSubInfo(final Object value);

  @BFieldCheckNotProcess
  Field _check_sIPhoneSubInfo();

  @BFieldNotProcess
  IInterface sIPhoneSubInfo();
}
