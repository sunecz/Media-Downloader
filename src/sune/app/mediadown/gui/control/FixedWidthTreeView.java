package sune.app.mediadown.gui.control;

import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeItem.TreeModificationEvent;
import javafx.scene.control.TreeView;
import javafx.scene.control.skin.TreeViewSkin;
import javafx.scene.text.Text;

/** @since 00.02.09 */
public class FixedWidthTreeView<T> extends TreeView<T> {
	
	private final EventHandler<TreeModificationEvent<T>> treeChangeHandler = (e) -> {
		if(e.wasAdded() || e.wasRemoved()) {
			skin().markCellsStale();
		}
		
		requestLayout();
	};
	
	public FixedWidthTreeView() {
		setSkin(new FixedWidthTreeView.FixedWidthTreeViewSkin<>(this));
		rootProperty().addListener((o, oldRoot, newRoot) -> {
			unbindRoot(oldRoot);
			bindRoot(newRoot);
		});
	}
	
	@SuppressWarnings("unchecked")
	private final FixedWidthTreeView.FixedWidthTreeViewSkin<T> skin() {
		return (FixedWidthTreeView.FixedWidthTreeViewSkin<T>) getSkin();
	}
	
	private final void unbindRoot(TreeItem<T> root) {
		if(root != null) {
			root.removeEventHandler(TreeItem.<T>treeNotificationEvent(), treeChangeHandler);
		}
	}
	
	private final void bindRoot(TreeItem<T> root) {
		if(root != null) {
			root.addEventHandler(TreeItem.<T>treeNotificationEvent(), treeChangeHandler);
			requestLayout();
		}
	}
	
	private static final class FixedWidthTreeViewSkin<T> extends TreeViewSkin<T> {
		
		private static final double ARROW_DEFAULT_WIDTH = 12.0;
		private static final double INDENT_PER_LEVEL = 12.0;
		
		// Detached nodes used only for measuring, so that the width does not depend on visible rows
		private final TreeCell<T> measureCell = new TreeCell<>();
		private final Text measureText = new Text();
		
		private boolean cellsStale;
		
		public FixedWidthTreeViewSkin(TreeView<T> control) {
			super(control);
			measureCell.setManaged(false);
			measureCell.setVisible(false);
			getChildren().add(measureCell);
		}
		
		protected final void markCellsStale() {
			cellsStale = true;
		}
		
		@Override
		protected void layoutChildren(double x, double y, double w, double h) {
			super.layoutChildren(x, y, w, h);
			
			if(cellsStale) {
				cellsStale = false;
				// The cells learn the disclosure node width only while being laid out, so the cells laid
				// out before it was known are indented incorrectly. Refresh them once in the next pulse.
				Platform.runLater(getSkinnable()::refresh);
			}
		}
		
		private final double itemWidth(TreeItem<T> item, int level) {
			measureText.setText(String.valueOf(item.getValue()));
			
			double gap = measureCell.getGraphicTextGap();
			double width = (level - 1) * INDENT_PER_LEVEL
					+ measureText.getLayoutBounds().getWidth()
					+ 3.0 * gap + 2.0 * ARROW_DEFAULT_WIDTH;
			
			// Include all items, even collapsed ones, so that the width never changes when expanding
			for(TreeItem<T> child : item.getChildren()) {
				width = Math.max(width, itemWidth(child, level + 1));
			}
			
			return width;
		}
		
		@Override
		protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset,
		        double leftInset) {
			TreeItem<T> root = getSkinnable().getRoot();
			
			if(root == null || root.getChildren().isEmpty()) {
				return super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
			}
			
			if(measureCell.getScene() != null) {
				measureCell.applyCss(); // Ensure the font from the theme is used
			}
			
			measureText.setFont(measureCell.getFont());
			
			double maxWidth = 0.0;
			
			for(TreeItem<T> item : root.getChildren()) {
				maxWidth = Math.max(maxWidth, itemWidth(item, 1));
			}
			
			return maxWidth;
		}
	}
}
