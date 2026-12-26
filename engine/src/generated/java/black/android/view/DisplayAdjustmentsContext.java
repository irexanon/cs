package black.android.view;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.view.DisplayAdjustments")
public interface DisplayAdjustmentsContext {
  @BMethodCheckNotProcess
  Method _check_setCompatibilityInfo();

  Void setCompatibilityInfo();
}
