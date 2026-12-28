package black.android.app.servertransaction;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Integer;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.servertransaction.ActivityLifecycleItem")
public interface ActivityLifecycleItemContext {
  @BMethodCheckNotProcess
  Method _check_getTargetState();

  Integer getTargetState();
}
