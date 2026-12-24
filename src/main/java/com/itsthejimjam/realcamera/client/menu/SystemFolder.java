package com.itsthejimjam.realcamera.client.menu;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.McWorld;
import com.itsthejimjam.realcamera.client.Toast;

import net.minecraft.client.Minecraft;

/**
 * The system's own folder window (File Explorer's on Windows), in a program of its own. Inside the game it runs other programs'
 * shell add-ons there too, and one of them took the whole game down (2026-12-17, fault in SHELL32.dll): outside, the worst is
 * that nothing is picked. Where no such window can be opened, the game's own list of folders ({@link FolderPickScreen}).
 */
public final class SystemFolder {
	/** The game tests switch it off: no window on the screen. */
	public static boolean use = true;
	private static volatile boolean open;

	/** ~ stands for a double quote (they do not survive a Windows command line); the folder comes in RDC_FOLDER. */
	private static final String WINDOWS = """
			$ErrorActionPreference = 'Stop'
			[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false
			Add-Type -AssemblyName System.Windows.Forms
			Add-Type -TypeDefinition ('
			using System; using System.Runtime.InteropServices;
			public static class RdcFolder {
			[ComImport, Guid(~DC1C5A9C-E88A-4DDE-A5A1-60F82A20AEF7~)] class Dialog { }
			[ComImport, Guid(~43826D1E-E718-42EE-BC55-A1E261C37BFE~), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)] interface Item {
			void BindToHandler(); void GetParent(); void GetDisplayName(uint kind, [MarshalAs(UnmanagedType.LPWStr)] out string name); }
			[ComImport, Guid(~42F85136-DB7E-439C-85F1-E4075D135FC8~), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)] interface FileDialog {
			[PreserveSig] int Show(IntPtr owner); void SetFileTypes(); void SetFileTypeIndex(); void GetFileTypeIndex(); void Advise(); void Unadvise();
			void SetOptions(uint o); void GetOptions(out uint o); void SetDefaultFolder(Item i); void SetFolder(Item i); void GetFolder(out Item i);
			void GetCurrentSelection(); void SetFileName(); void GetFileName(); void SetTitle([MarshalAs(UnmanagedType.LPWStr)] string t);
			void SetOkButtonLabel(); void SetFileNameLabel(); void GetResult(out Item i); }
			[DllImport(~shell32.dll~, CharSet = CharSet.Unicode, PreserveSig = false)] static extern void SHCreateItemFromParsingName(string path, IntPtr none, ref Guid id, [MarshalAs(UnmanagedType.Interface)] out Item item);
			public static string Pick(IntPtr owner, string start) {
			FileDialog d = (FileDialog) new Dialog(); uint o; d.GetOptions(out o); d.SetOptions(o | 0x20 | 0x40); d.SetTitle(~Save photos to~);
			try { Guid id = typeof(Item).GUID; Item at; SHCreateItemFromParsingName(start, IntPtr.Zero, ref id, out at); d.SetFolder(at); } catch (Exception) { }
			int r = d.Show(owner); if (r == unchecked((int) 0x800704C7)) return ~~; if (r != 0) Marshal.ThrowExceptionForHR(r);
			Item got; d.GetResult(out got); string path; got.GetDisplayName(0x80058000, out path); return path; } }
			'.Replace('~', [string][char]34))
			$top = New-Object System.Windows.Forms.Form
			$top.TopMost = $true; $top.ShowInTaskbar = $false; $top.FormBorderStyle = 'None'; $top.Opacity = 0; $top.StartPosition = 'CenterScreen'
			$top.Size = New-Object System.Drawing.Size 1, 1
			$top.Show(); $top.Activate()
			[Console]::Write([RdcFolder]::Pick($top.Handle, $env:RDC_FOLDER))
			""";

	private SystemFolder() {
	}

	/** {@code got} hears of the folder on the game's thread, and nothing when the window was closed. */
	public static void pick(File start, Consumer<File> got) {
		if (open) {
			return;
		}
		File from = start.getAbsoluteFile().toPath().normalize().toFile();
		from.mkdirs();
		List<String> command = use ? command(System.getProperty("os.name", "").toLowerCase(Locale.ROOT), from) : null;
		if (command == null) {
			inGame(from, got);
			return;
		}
		open = true;
		Toast.show("Pick a folder in the window that opens");
		Thread t = new Thread(() -> {
			String path = null;   // "" = closed without picking
			try {
				path = run(command, from);
			} catch (IOException | RuntimeException e) {
				PhotoMode.LOGGER.warn("[Photo Mode] the system's folder window did not open", e);
			} catch (InterruptedException e) {
				path = "";
			}
			String answer = path;
			Minecraft.getInstance().execute(() -> {
				open = false;
				if (answer == null) {
					inGame(from, got);
				} else if (!answer.isEmpty()) {
					got.accept(new File(answer));
				}
			});
		}, "RDC folder window");
		t.setDaemon(true);
		t.start();
	}

	private static void inGame(File from, Consumer<File> got) {
		McWorld.setScreen(new FolderPickScreen(Mc.screen(), from, got));
	}

	private static List<String> command(String os, File from) {
		if (os.startsWith("windows")) {
			return List.of("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-STA", "-Command", WINDOWS.replace("\r", ""));
		}
		if (os.contains("mac")) {
			return List.of("osascript", "-e", "on run a", "-e", "POSIX path of (choose folder with prompt \"Save photos to\" default location (POSIX file (item 1 of a)))",
					"-e", "end run", from.getPath());
		}
		return List.of("zenity", "--file-selection", "--directory", "--title=Save photos to", "--filename=" + from.getPath() + File.separator);
	}

	/** The picked path, "" when the window was closed; throws when there was no window. */
	static String run(List<String> command, File from) throws IOException, InterruptedException {
		ProcessBuilder b = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD);
		b.environment().put("RDC_FOLDER", from.getPath());
		Process p = b.start();
		p.getOutputStream().close();
		String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
		int code = p.waitFor();
		boolean windows = command.get(0).startsWith("powershell");
		if (code != 0 && (windows || code != 1)) {   // osascript and zenity: 1 = closed
			throw new IOException("exit code " + code);
		}
		return code == 0 ? out : "";
	}
}
