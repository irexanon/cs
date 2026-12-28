package black.android.app;

import android.content.Intent;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.PendingIntent")
public interface PendingIntentJBMR2Context {
  @BMethodCheckNotProcess
  Method _check_getIntent();

  Intent getIntent();
}
