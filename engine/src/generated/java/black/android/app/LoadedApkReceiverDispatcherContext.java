package black.android.app;

import android.content.BroadcastReceiver;
import android.content.IIntentReceiver;
import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.LoadedApk$ReceiverDispatcher")
public interface LoadedApkReceiverDispatcherContext {
  @BMethodCheckNotProcess
  Method _check_getIIntentReceiver();

  IInterface getIIntentReceiver();

  @BFieldSetNotProcess
  void _set_mIIntentReceiver(final Object value);

  @BFieldCheckNotProcess
  Field _check_mIIntentReceiver();

  @BFieldNotProcess
  IIntentReceiver mIIntentReceiver();

  @BFieldSetNotProcess
  void _set_mReceiver(final Object value);

  @BFieldCheckNotProcess
  Field _check_mReceiver();

  @BFieldNotProcess
  BroadcastReceiver mReceiver();
}
