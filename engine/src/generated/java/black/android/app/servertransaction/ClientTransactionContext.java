package black.android.app.servertransaction;

import android.os.IBinder;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;
import java.util.List;

@BClassNameNotProcess("android.app.servertransaction.ClientTransaction")
public interface ClientTransactionContext {
  @BFieldSetNotProcess
  void _set_mActivityCallbacks(final Object value);

  @BFieldCheckNotProcess
  Field _check_mActivityCallbacks();

  @BFieldNotProcess
  List<Object> mActivityCallbacks();

  @BFieldSetNotProcess
  void _set_mActivityToken(final Object value);

  @BFieldCheckNotProcess
  Field _check_mActivityToken();

  @BFieldNotProcess
  IBinder mActivityToken();

  @BFieldSetNotProcess
  void _set_mLifecycleStateRequest(final Object value);

  @BFieldCheckNotProcess
  Field _check_mLifecycleStateRequest();

  @BFieldNotProcess
  Object mLifecycleStateRequest();
}
