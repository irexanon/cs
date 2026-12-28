package black.android.os;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Integer;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.os.UserHandle")
public interface UserHandleStatic {
  @BMethodCheckNotProcess
  Method _check_myUserId();

  Integer myUserId();
}
