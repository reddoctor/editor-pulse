package dev.editorpulse;

import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.event.EditorFactoryEvent;
import com.intellij.openapi.editor.event.EditorFactoryListener;

public final class PulseEditorListener implements EditorFactoryListener {
    @Override
    public void editorCreated(EditorFactoryEvent event) {
        if (event.getEditor().getEditorKind() == EditorKind.MAIN_EDITOR) {
            PulseService.getInstance().attach(event.getEditor());
        }
    }

    @Override
    public void editorReleased(EditorFactoryEvent event) {
        if (event.getEditor().getEditorKind() == EditorKind.MAIN_EDITOR) {
            PulseService.getInstance().detach(event.getEditor());
        }
    }
}
