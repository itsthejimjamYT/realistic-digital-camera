package com.itsthejimjam.realcamera.client.menu;

import java.io.File;

import com.itsthejimjam.realcamera.client.print.CardFiles;

import net.minecraft.network.chat.Component;

/** How much room this world's card photos take on the PC, for the screens with an Open Folder button. */
final class FolderSize {
	private volatile long bytes = -1;
	private int looks;

	/** Look again, a moment later: photos just taken or deleted are still on their way to the disk. */
	void look() {
		File dir = CardFiles.dir();
		int mine = ++looks;
		EditingStationScreen.READER.execute(() -> {
			try {
				Thread.sleep(bytes < 0 ? 0 : 500);
			} catch (InterruptedException e) {
				return;
			}
			if (mine == looks) {
				bytes = CardFiles.bytes(dir);
			}
		});
	}

	/** "Card photos: 84 MB", empty until it is known. */
	String text() {
		return bytes < 0 ? "" : Component.translatable("gui.realcamera.folder_size", CardFiles.sizeText(bytes)).getString();
	}

	String number() {
		return bytes < 0 ? "" : CardFiles.sizeText(bytes);
	}
}
