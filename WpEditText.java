package app.wpdmobile;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.EditText;

/** EditText that reports cursor / selection moves so the B/I/U buttons can follow. */
public class WpEditText extends EditText {

    public interface SelectionListener {
        void onSelectionChanged(int start, int end);
    }

    private SelectionListener listener;

    public WpEditText(Context context) {
        super(context);
    }

    public WpEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public WpEditText(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setSelectionListener(SelectionListener l) {
        listener = l;
    }

    @Override
    protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (listener != null) listener.onSelectionChanged(selStart, selEnd);
    }
}
