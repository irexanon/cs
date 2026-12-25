package black.android.os;

import java.io.FileDescriptor;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BMethod;

@BClassName("android.os.MemoryFile")
public interface MemoryFile {
    @BMethod
    FileDescriptor getFileDescriptor();
}
