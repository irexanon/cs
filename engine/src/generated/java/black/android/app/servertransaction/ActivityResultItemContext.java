package black.android.app.servertransaction;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;
import java.util.List;

@BClassNameNotProcess("android.app.servertransaction.ActivityResultItem")
public interface ActivityResultItemContext {
  @BFieldSetNotProcess
  void _set_mResultInfoList(final Object value);

  @BFieldCheckNotProcess
  Field _check_mResultInfoList();

  @BFieldNotProcess
  List mResultInfoList();
}
