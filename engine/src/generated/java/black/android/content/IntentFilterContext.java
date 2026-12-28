package black.android.content;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Field;
import java.util.List;

@BClassNameNotProcess("android.content.IntentFilter")
public interface IntentFilterContext {
  @BFieldSetNotProcess
  void _set_mActions(final Object value);

  @BFieldCheckNotProcess
  Field _check_mActions();

  @BFieldNotProcess
  List<String> mActions();

  @BFieldSetNotProcess
  void _set_mCategories(final Object value);

  @BFieldCheckNotProcess
  Field _check_mCategories();

  @BFieldNotProcess
  List<String> mCategories();
}
