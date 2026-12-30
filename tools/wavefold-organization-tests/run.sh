#!/usr/bin/env bash
set -euo pipefail
build=../../.android-build
jdk="$build/jdk/bin"
cache="$build/gradle-home/caches/modules-2/files-2.1"
jar() { find "$cache/$1/$2/$3" -name '*.jar' -print -quit; }
cp="app/build/tmp/kotlin-classes/prodRelease:sharedUi/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar:shared/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar:$(jar org.jetbrains.kotlin kotlin-stdlib 2.5.0):$(jar org.jetbrains.kotlinx kotlinx-coroutines-core-jvm 1.11.0):$(jar org.jetbrains.kotlinx kotlinx-serialization-json-jvm 1.13.0):$(jar org.jetbrains.kotlinx kotlinx-serialization-core-jvm 1.13.0):$build/sdk/platforms/android-36/android.jar"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
"$jdk/javac" -cp "$cp" -d "$out" tools/wavefold-organization-tests/OrganizationCheck.java
"$jdk/java" -cp "$out:$cp" OrganizationCheck
python - <<'PY'
from pathlib import Path
p=Path("app/src/main/java/app/wavefold/player")
o=(p/"ui/screens/LibraryOrganizer.kt").read_text()
m=(p/"MainActivity.kt").read_text()
menu=o[o.index("fun FolderMenu("):o.index("fun openCard(")]
assert "ActionRowStyle.Menu" in menu and "ActionRow(SfIcons.Pencil" in menu
assert "wavefold_folder_move_up" not in menu and "wavefold_folder_move_down" not in menu
assert "LibraryOrganizationStore.reorderCards(scope, visible, baseline, from, to)" in o
assert "folders.filterNot { it.browseId in pinnedIds } + archive + create" in o
assert o.count("state.visibleAtRoot(it.browseId, pinnedIds)") >= 4
assert o.count("state.visibleInFolder(it.browseId,") >= 2
assert "confirmingDelete" in menu and "LibraryOrganizationStore.deleteFolder(folder.id)" in menu
assert "AppSettings.unpinPlaylist(cardId)" in menu
assert "FolderActionsDialog" not in o and "WavefoldOptionsDialog" not in o
assert "organizer.FolderMenu(folderId" in m and "return@folderOrBrowse" in m
assert "if (LibraryOrganizationStore.folderId(id) != null)" in m
assert "openBrowseMenu(BrowseTarget(browseId = id" in m and "browseMenuOrigin = LongPressOrigin.consume()" in m
assert "organizer.page(id)?.let { navigator.push(AppRoute.LibraryShowAll(it)) }" in m
assert "ConfirmationAlert(" in o and o.count("SheetTopBar(")==2
screen=Path("sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/screens/LibraryScreen.kt").read_text()
drag=Path("sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/screens/LibraryReorder.kt").read_text()
gesture=Path("sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/components/LongPressOrigin.kt").read_text()
assert screen.count("ReorderableLibraryCard(") == 3
assert "DragAxis.Horizontal" in screen and "DragAxis.Vertical" in screen and "DragAxis.Grid" in screen
assert "drop && id != destination" in drag
assert "shifted.animateTo(requestedShift, spring(" in drag and "Spring.DampingRatioNoBouncy" in drag
assert "LibraryDragSlots.destination(index,from,to)" in drag
assert "motion.animateTo(end, spring(" in drag and "snapshotFlow" in drag and "withTimeoutOrNull(500L)" in drag
assert "LibraryDragSlots.advance(raw.x, step.x" in drag and "LibraryDragSlots.advance(raw.y, step.y" in drag
assert "LibraryDragSlots.shouldSwitch(" in drag
assert "animationSpec = if (motionReduced) snap() else spring(" in drag
assert "val shifted = remember(activeId)" in drag and "val liftScale = animateFloatAsState(" in drag
assert "snapshotFlow { drag.displacement(id) }.collect" in drag and "shifted.snapTo(requestedShift)" in drag
assert "if (!moved) currentHold?.invoke()" in gesture and "currentDrag.finish(dropped)" in gesture
assert "orderCollections = organizer::ordered" in m and "reorderCollections = organizer::reorder" in m
components=p/"ui/components"
ios=(components/"IosMenu.kt").read_text()
held=(components/"HeldContextMenu.kt").read_text()
browse=(components/"BrowseActionsMenu.kt").read_text()
assert "menuBackdrop = pageBackdrop" in m
assert "(browseActions != null && !browseRenameInSheet)" in m
assert "Modifier.iosMenuPanel(translucent = true, backdrop = menuBackdrop, hazeState = hazeState)" in held
assert "IosMenuContents { actions(menuItem) }" in held and "IosMenuContents { content(menuItem) }" in ios
assert "awaitMenuStill(menuBackdrop)" in held and "awaitMenuStill(backdrop)" in ios
assert "val blurs = translucent && !reduceDynamicBlur" in ios and "colors.fill" in ios
assert menu.count("IosMenuSeparator()") == 2
assert "if (onOpen != null || onShare != null) IosMenuSeparator()" in browse
assert "if (hasOrganization) IosMenuSeparator()" in browse
assert "if (onDelete != null || onDeleteDownload != null) IosMenuSeparator()" in browse
print("Held collection and player overflow use the identical glass panel, row layers and grouped separators")
print("Folder long-press uses the same held card, menu rows, inline confirmation and navigation as playlist cards")
PY
