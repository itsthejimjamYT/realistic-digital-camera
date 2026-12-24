package com.itsthejimjam.realcamera.test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.Worlds;
import com.itsthejimjam.realcamera.block.TripodBlock;
import com.itsthejimjam.realcamera.block.TripodBlockEntity;
import com.itsthejimjam.realcamera.card.MemoryCard;
import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.Freeze;
import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.McWorld;
import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.itsthejimjam.realcamera.client.PhotoModeSession;
import com.itsthejimjam.realcamera.client.print.CardFiles;
import com.itsthejimjam.realcamera.menu.EditingStationMenu;
import com.itsthejimjam.realcamera.test.harness.impl.Mcx;
import com.itsthejimjam.realcamera.test.harness.impl.WorldBuilderImpl;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Two players: RDC_MP=host opens a world to this computer only (loopback, no announcement on the network) and starts a second hidden
 * game from its own command line as RDC_MP=guest, in its own game folder. They take turns through small files (RDC_MP_DIR).
 * tools: _scratch/rdcport/mp.sh &lt;node&gt;. The guest's lines are in guest.log there.
 */
public class RdcMpTest extends RdcSmokeTest {
	private static final int GREEN = 0x30C840, PINK = 0xE03CC8;
	private static final Path DIR = Path.of(System.getenv("RDC_MP_DIR") == null ? "." : System.getenv("RDC_MP_DIR"));
	private String guest;
	private Process other;

	@Override
	public void runTest(ClientGameTestContext context) {
		ctx = context;
		note("java " + System.getProperty("java.version"));
		try {
			if (System.getenv("RDC_MP").equals("guest")) {
				guest();
			} else {
				host();
			}
		} catch (Throwable t) {
			note("WRONG FAILED: " + t);
			put("failed", String.valueOf(t));
			throw t instanceof RuntimeException r ? r : new RuntimeException(t);
		} finally {
			if (other != null) {
				other.destroyForcibly();
			}
		}
		note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
	}

	// ---- the host ----

	private void host() throws IOException {
		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			server = world.getServer();
			ctx.waitTicks(40);
			int port = ctx.computeOnClient(mc -> {
				MinecraftServer s = mc.getSingleplayerServer();
				s.setUsesAuthentication(false);
				int p;
				try (java.net.ServerSocket free = new java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
					p = free.getLocalPort();
				}
				s.getConnection().startTcpServerListener(java.net.InetAddress.getByName("127.0.0.1"), p);   // what "Open to LAN" does, for this PC only
				return p;
			});
			put("port", String.valueOf(port));
			startGuest();
			MinecraftServer host = ctx.computeOnClient(Minecraft::getSingleplayerServer);
			watch(() -> host.getConnection().getConnections());
			guest = await("g_in", 240);
			check("the guest is in the world", () -> Minecraft.getInstance().level.players().size() == 2);
			BlockPos p0 = server.computeOnServer(s -> host(s).blockPosition());
			int x = p0.getX(), y = p0.getY(), z = p0.getZ();
			server.runCommand("time set 6000");
			server.runCommand("gamemode creative " + guest);

			// the guest's camera, seen by the host
			tp(guest, x + 4, y, z, 90, 0);
			tp(hostName(), x, y, z, -90, 0);
			give(guest, body(card()));
			turn("a_go", "a_up");
			ctx.waitTicks(20);
			shot("host_sees_guest");
			long t0 = time();
			turn("a_seen", "a_done");
			note("  the world ran " + (time() - t0) + " ticks meanwhile");
			long t1 = time();
			ctx.waitTicks(20);
			long ran = time() - t1;
			check("the world still runs after the guest's click (" + ran + " ticks)", () -> ran >= 10);

			// the host's own long exposure with a guest in the world
			give(hostName(), body(card()));
			ctx.waitTicks(10);
			click(RIGHT);
			longExposure("CARD 1/36");
			click(RIGHT);
			long t2 = time();
			ctx.waitTicks(20);
			long ran2 = time() - t2;
			check("the world runs again after the host's (" + ran2 + " ticks)", () -> ran2 >= 10);

			// the guest prints a big photo and hangs it
			server.runCommand("fill " + (x + 2) + " " + y + " " + (z + 4) + " " + (x + 6) + " " + (y + 3) + " " + (z + 4) + " minecraft:stone");
			BlockPos station = new BlockPos(x + 6, y, z);
			server.runCommand("setblock " + (x + 6) + " " + y + " " + z + " realcamera:editing_station");
			ctx.waitTicks(5);
			openStation(guest, station);
			turn("b_open", "b_ready");
			server.runOnServer(s -> fill((EditingStationMenu) player(s, guest).containerMenu, card("print_me.png")));
			turn("b_set", "b_printed");
			ItemStack print = ItemStack.EMPTY;
			for (int i = 0; i < 200 && print.isEmpty(); i++) {
				ctx.waitTicks(2);
				print = server.computeOnServer(s -> player(s, guest).containerMenu instanceof EditingStationMenu m ? m.getSlot(2).getItem().copy() : ItemStack.EMPTY);
			}
			ItemStack made = print;
			serverCheck("the guest's print came out of the station", s -> made.is(PhotoMode.PRINT_ITEM));
			server.runOnServer(s -> {
				((EditingStationMenu) player(s, guest).containerMenu).getSlot(2).set(ItemStack.EMPTY);
				player(s, guest).closeContainer();
			});
			tp(guest, x + 4, y, z + 1, 0, 0);
			give(guest, print);
			turn("b_hang", "b_hung");
			tp(guest, x + 4, y, z - 3, 0, 0);
			tp(hostName(), x + 4, y, z + 1, 0, 0);
			give(hostName(), ItemStack.EMPTY);
			waitPrints(1);
			check("the host sees the guest's print", () -> printsShown() == 1);
			checkPrintColour("host_sees_print");

			// the host's print, seen by the guest
			server.runCommand("fill " + (x + 12) + " " + y + " " + (z + 4) + " " + (x + 16) + " " + (y + 3) + " " + (z + 4) + " minecraft:stone");
			openStation(hostName(), new BlockPos(x + 6, y, z));
			ctx.waitTicks(10);
			byte[] jpeg = jpeg(GREEN);
			ItemStack hosts = server.computeOnServer(s -> {
				EditingStationMenu m = (EditingStationMenu) host(s).containerMenu;
				fill(m, card());
				m.print(host(s), 1, jpeg);
				ItemStack out = m.getSlot(2).getItem().copy();
				for (int i = 0; i < 4; i++) {
					m.getSlot(i).set(ItemStack.EMPTY);
				}
				host(s).closeContainer();
				return out;
			});
			ctx.runOnClient(mc -> McWorld.setScreen(null));
			tp(hostName(), x + 14, y, z + 1, 0, 0);
			give(hostName(), hosts);
			ctx.waitTicks(20);
			click(RIGHT);
			waitPrints(2);
			checkPrintColour("host_own_print", true);
			tp(hostName(), x + 14, y, z - 3, 0, 0);
			tp(guest, x + 14, y, z + 1, 0, 0);
			give(guest, ItemStack.EMPTY);
			turn("c_look", "c_seen");

			// the guest stands a print on a block and turns it; then puts one in an album
			server.runCommand("setblock " + (x + 34) + " " + y + " " + (z + 2) + " minecraft:stone");
			tp(hostName(), x + 34, y, z - 4, 0, 0);
			tp(guest, x + 34, y, z, 0, 17);
			give(guest, made);
			turn("s_stand", "s_stood");
			ctx.waitTicks(10);
			check("the host sees the guest's print stand, turned once: " + ctx.computeOnClient(mc -> standing()), () -> standing().equals("turn 9"));
			shot("host_sees_standing");
			server.runOnServer(s -> {
				for (var e : s.overworld().getEntitiesOfClass(com.itsthejimjam.realcamera.print.PrintEntity.class,
						new net.minecraft.world.phys.AABB(new BlockPos(x + 34, y, z + 2)).inflate(4), e -> e.stand() != null)) {
					e.discard();
				}
				player(s, guest).getInventory().setItem(5, made.copy());
			});
			tp(guest, x + 34, y, z, 0, -30);
			give(guest, new ItemStack(PhotoMode.PHOTO_ALBUM));
			turn("s_album", "s_albumed");
			serverCheck("the guest's album: one print in it with its line, none left in the pockets", s -> {
				var pages = com.itsthejimjam.realcamera.print.Album.pages(player(s, guest).getMainHandItem());
				return pages.size() == 1 && pages.get(0).note().equals("ours") && player(s, guest).getInventory().countItem(PhotoMode.PRINT_ITEM) == 0;
			});
			give(guest, ItemStack.EMPTY);

			// a tripod the guest uses and the host breaks
			BlockPos stand = new BlockPos(x + 24, y, z + 2);
			tp(guest, x + 24, y, z, 0, 10);
			tp(hostName(), x + 28, y, z + 2, 90, 0);
			server.runOnServer(s -> {
				var level = s.overworld();
				var st = PhotoMode.TRIPOD.defaultBlockState();
				level.setBlock(stand, st, 2);
				level.setBlock(stand.above(), st.setValue(TripodBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
				player(s, guest).setGameMode(net.minecraft.world.level.GameType.SURVIVAL);   // items leave the hand
			});
			give(guest, body(ItemStack.EMPTY));
			turn("d_mount", "d_mounted");
			give(guest, card());
			turn("d_card", "d_carded");
			give(guest, ItemStack.EMPTY);
			turn("d_shoot", "d_shot");
			serverCheck("the camera and card the guest put on the stand are there", s -> s.overworld().getBlockEntity(stand) instanceof TripodBlockEntity be
					&& photos(be.getCamera()) == 0);
			check("the host's game has the stand's camera too", () -> Minecraft.getInstance().level.getBlockEntity(stand) instanceof TripodBlockEntity be
					&& PhotoMode.isCameraBody(be.getCamera()));
			shot("host_sees_tripod");
			server.runOnServer(s -> s.overworld().getBlockState(stand).attack(s.overworld(), stand, host(s)));
			turn("d_broken", "d_after");
			int lying = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
					new net.minecraft.world.phys.AABB(stand).inflate(6), e -> PhotoMode.isCameraBody(e.getItem())).size());
			int pockets = server.computeOnServer(s -> player(s, guest).getInventory().countItem(PhotoMode.CAMERA_BODY));   // (any slot: the tripod may be picked up first)
			check("the broken stand dropped its camera, once: " + lying + " on the ground, " + pockets + " picked up by the guest", () -> lying + pockets == 1);
			server.runCommand("kill @e[type=item]");

			// the guest leaves and comes back
			turn("f_leave", "f_left");
			String again = await("f_in", 120);
			check("the same guest is back", () -> again.equals(guest));

			// the creative camera of a guest: photo; then the host closes the world under it
			tp(guest, x + 4, y, z + 1, 0, 0);
			give(guest, new ItemStack(PhotoMode.CREATIVE_CAMERA));
			turn("g_creative", "g_raised");
		}
		put("h_closed", "");
		await("g_done", 60);
		String lines = read("g_done");
		check("the guest's own checks: " + lines, () -> lines.equals("0"));
	}

	// ---- the guest ----

	private void guest() throws IOException {
		String address = "127.0.0.1:" + await("port", 60);
		join(address);
		put("g_in", ctx.computeOnClient(mc -> mc.player.getScoreboardName()));

		await("a_go", 120);
		waitHand(PhotoMode.CAMERA_BODY);
		click(RIGHT);
		refused("camera");
		check("guest: no Freeze Time in another player's world", () -> !Freeze.canFreeze());
		put("a_up", "");
		await("a_seen", 60);
		shot("guest_refused");
		put("a_done", "");

		await("b_open", 120);
		for (int i = 0; i < 100 && ctx.computeOnClient(mc -> stationScreen() == null); i++) {
			ctx.waitTicks(2);
		}
		check("guest: the editing station opens", () -> stationScreen() != null);
		ctx.runOnClient(mc -> {
			CardFiles.dir().mkdirs();
			javax.imageio.ImageIO.write(noise(PINK), "png", new File(CardFiles.dir(), "print_me.png"));
		});
		put("b_ready", "");
		await("b_set", 60);
		waitStation();
		check("guest: print size M", () -> stationScreen().testPrint(2));
		put("b_printed", "");
		await("b_hang", 120);
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		waitHand(PhotoMode.PRINT_ITEM);
		ctx.waitTicks(20);
		click(RIGHT);
		waitPrints(1);
		check("guest: own print hangs with its picture", () -> printsShown() == 1);
		checkPrintColour("guest_own_print");
		put("b_hung", "");

		await("c_look", 120);
		waitPrints(2);
		check("guest: both prints have their picture", () -> printsShown() == 2);
		checkPrintColour("guest_sees_print", true);
		put("c_seen", "");

		await("s_stand", 120);
		waitHand(PhotoMode.PRINT_ITEM);
		ctx.waitTicks(20);
		click(RIGHT);
		ctx.waitTicks(20);
		click(RIGHT);
		ctx.waitTicks(10);
		check("guest: own print stands, turned once: " + ctx.computeOnClient(mc -> standing()), () -> standing().equals("turn 9"));
		shot("guest_standing");
		put("s_stood", "");
		await("s_album", 60);
		waitHand(PhotoMode.PHOTO_ALBUM);
		ctx.waitTicks(10);
		click(RIGHT);
		ctx.waitTicks(10);
		for (String press : new String[] {"add", "pick", "note"}) {
			boolean there = ctx.computeOnClient(mc -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.AlbumScreen a && a.testPress(press, -1));
			check("guest: album, " + press, () -> there);
			ctx.waitTicks(10);
		}
		ctx.getInput().typeChars("ours");
		ctx.waitTicks(5);
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		ctx.waitTicks(20);
		put("s_albumed", "");

		await("d_mount", 60);
		waitHand(PhotoMode.CAMERA_BODY);
		ctx.waitTicks(20);
		click(RIGHT);
		ctx.waitTicks(10);
		put("d_mounted", "");
		await("d_card", 60);
		waitHand(PhotoMode.CARD_STANDARD);
		click(RIGHT);
		ctx.waitTicks(10);
		put("d_carded", "");
		await("d_shoot", 60);
		ctx.waitTicks(10);
		click(RIGHT);
		ctx.waitTicks(40);
		refused("tripod");
		put("d_shot", "");
		await("d_broken", 60);
		ctx.waitTicks(20);
		check("guest: the broken stand is gone here too, the view is the player's", () -> !PhotoModeSession.isActive()
				&& Minecraft.getInstance().getCameraEntity() == Minecraft.getInstance().player);
		put("d_after", "");

		await("f_leave", 60);
		ctx.runOnClient(Mcx::leaveServer);
		for (int i = 0; i < 200 && ctx.computeOnClient(Mcx::inWorld); i++) {
			ctx.waitTicks(1);
		}
		put("f_left", "");
		ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
		ctx.waitTicks(40);
		join(address);
		waitPrints(2);
		check("guest: after rejoining both prints have their picture", () -> printsShown() == 2);
		put("f_in", ctx.computeOnClient(mc -> mc.player.getScoreboardName()));

		await("g_creative", 60);
		waitHand(PhotoMode.CREATIVE_CAMERA);
		ctx.waitTicks(20);
		checkPrintColour("guest_rejoined_print");
		click(RIGHT);
		refused("creative camera");
		put("g_raised", "");
		await("h_closed", 120);
		for (int i = 0; i < 400 && ctx.computeOnClient(Mcx::inWorld); i++) {
			ctx.waitTicks(1);
		}
		ctx.waitTicks(20);
		check("guest: the host closed the world, the camera is down", () -> !Mcx.inWorld(Minecraft.getInstance()) && !PhotoModeSession.isActive());
		shot("guest_disconnected");
		ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
		ctx.waitTicks(5);
		put("g_done", String.valueOf(wrong));
	}

	/** The mod is singleplayer only (PhotoModeSession.enter says so to the player): in another player's world the camera stays down. */
	private void refused(String what) {
		check("guest: the " + what + " stays down in another player's world", () -> !PhotoModeSession.isActive()
				&& Minecraft.getInstance().getCameraEntity() == Minecraft.getInstance().player);
	}

	/** RDC_NET=1: how a connection stands, when a guest does not get in. */
	private static void watch(java.util.function.Supplier<Object> of) {
		if (System.getenv("RDC_NET") == null) {
			return;
		}
		Thread t = new Thread(() -> {
			try {
				for (int i = 0; i < 10; i++) {
					Thread.sleep(4000);
					Object o = of.get();
					for (Object c : o instanceof java.util.Collection<?> list ? List.copyOf(list) : o == null ? List.of() : List.of(o)) {
						String line = "  net " + c.getClass().getSimpleName();
						for (Class<?> k = c.getClass(); k != null; k = k.getSuperclass()) {
							for (var fd : k.getDeclaredFields()) {
								if (java.lang.reflect.Modifier.isStatic(fd.getModifiers())) {
									continue;
								}
								fd.setAccessible(true);
								Object v = fd.get(c);
								if (v instanceof io.netty.channel.Channel ch) {
									line += " | channel " + ch + " open " + ch.isOpen() + " autoRead " + ch.config().isAutoRead() + " writable " + ch.isWritable()
											+ " pipeline " + ch.pipeline().names();
									for (Class<?> n = ch.getClass(); n != null; n = n.getSuperclass()) {
										for (var nf : n.getDeclaredFields()) {
											if (nf.getName().equals("selectionKey") || nf.getName().equals("readPending")) {
												nf.setAccessible(true);
												Object nv = nf.get(ch);
												line += " | " + nf.getName() + " " + (nv instanceof java.nio.channels.SelectionKey key
														? "listens for " + key.interestOps() + " (1 = reading), bytes waiting " + ((java.nio.channels.SocketChannel) key.channel()).socket().getInputStream().available() : nv);
											}
										}
									}
								} else if (v instanceof net.minecraft.network.PacketListener || v instanceof java.util.Queue || v instanceof Number || v instanceof Boolean) {
									line += " | " + fd.getName() + " " + (v instanceof net.minecraft.network.PacketListener ? v.getClass().getSimpleName() : v);
								}
							}
						}
						System.out.println("[rdctest] " + line);
					}
				}
			} catch (Throwable e) {
				System.out.println("[rdctest]   net: " + e);
			}
		}, "rdc net watch");
		t.setDaemon(true);
		t.start();
	}

	private static Object connecting() {
		var screen = Mcx.screen(Minecraft.getInstance());
		try {
			for (var fd : screen == null ? new java.lang.reflect.Field[0] : screen.getClass().getDeclaredFields()) {
				if (fd.getType() == net.minecraft.network.Connection.class) {
					fd.setAccessible(true);
					return fd.get(screen);
				}
			}
		} catch (ReflectiveOperationException e) {
			return null;
		}
		return null;
	}

	private void join(String address) {
		ctx.runOnClient(mc -> Mcx.startConnecting(mc, address));
		ctx.waitTicks(20);   // (the connection is made on a thread of its own)
		watch(RdcMpTest::connecting);
		// Minecraft 1.19.2 (Fabric) and 1.20.1 (Forge), seen: some joins hang before a single packet is read, below any mod's code.
		// As a player would: cancel and join again (the log says so).
		for (int go = 0; go < 4; go++) {
			for (int i = 0; i < 300 && ctx.computeOnClient(mc -> connecting() != null); i++) {
				ctx.waitTicks(1);
			}
			if (ctx.computeOnClient(mc -> connecting() == null)) {
				break;
			}
			note("  the join hung, trying again");
			ctx.runOnClient(mc -> ((net.minecraft.network.Connection) connecting()).disconnect(net.minecraft.network.chat.Component.nullToEmpty("again")));
			ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> Mcx.startConnecting(mc, address));
			ctx.waitTicks(20);
		}
		WorldBuilderImpl.waitForWorldLoad((com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext) (Object) ctx);
		ctx.waitTicks(40);
	}

	// ---- both ----

	/** Two seconds by hand (setting as the full test does). */
	private void longExposure(String cardAfter) {
		ctx.runOnClient(mc -> {
			FilterSession.setShootModeIndex(3);
			FilterSession.setIsoModeIndex(1);
			for (int i = 0; i < FilterSession.SHUTTER_OPTIONS.length; i++) {
				FilterSession.setShutterIndex(i);
				if (Math.abs(FilterSession.getShutterSeconds() - 2.0) < 0.2) {
					break;
				}
			}
		});
		boolean will = ctx.computeOnClient(mc -> PhotoModeSession.willLongExpose());
		int written = ctx.computeOnClient(mc -> PhotoCapture.savedCount());
		ctx.runOnClient(mc -> PhotoCapture.request());
		for (int i = 0; i < 300 && ctx.computeOnClient(mc -> PhotoCapture.savedCount()) == written; i++) {
			ctx.waitTicks(2);   // (its name is on the card before it is written)
		}
		for (int i = 0; i < 600 && !ctx.computeOnClient(mc -> PhotoModeSession.cardLabel()).equals(cardAfter); i++) {
			ctx.waitTicks(2);
		}
		check("a two second exposure (" + will + ") lands on the card", () -> will && PhotoModeSession.cardLabel().equals(cardAfter));
		ctx.runOnClient(mc -> FilterSession.resetAll());
		ctx.waitTicks(10);
	}

	private static String standing() {
		for (var e : Minecraft.getInstance().level.entitiesForRendering()) {
			if (e instanceof com.itsthejimjam.realcamera.print.PrintEntity p && p.stand() != null) {
				return "turn " + p.stand().turn();
			}
		}
		return "none";
	}

	private void waitPrints(int n) {
		for (int i = 0; i < 150 && ctx.computeOnClient(mc -> printsShown()) < n; i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(20);
	}

	private void waitHand(net.minecraft.world.item.Item item) {
		for (int i = 0; i < 150 && !ctx.computeOnClient(mc -> mc.player != null && mc.player.getMainHandItem().is(item)); i++) {
			ctx.waitTicks(2);
		}
		check("the hand holds " + item, () -> Minecraft.getInstance().player.getMainHandItem().is(item));
	}

	private static java.awt.image.BufferedImage noise(int colour) {
		var img = new java.awt.image.BufferedImage(1500, 1500, java.awt.image.BufferedImage.TYPE_INT_RGB);
		var rnd = new java.util.Random(7);
		for (int y = 0; y < 1500; y++) {
			for (int x = 0; x < 1500; x++) {
				int d = rnd.nextInt(61) - 30, r = (colour >> 16 & 255) + d, g = (colour >> 8 & 255) + d, b = (colour & 255) + d;
				img.setRGB(x, y, Math.max(0, Math.min(255, r)) << 16 | Math.max(0, Math.min(255, g)) << 8 | Math.max(0, Math.min(255, b)));
			}
		}
		return img;
	}

	private static byte[] jpeg(int colour) {
		try {
			var out = new java.io.ByteArrayOutputStream();
			javax.imageio.ImageIO.write(noise(colour), "jpg", out);
			return out.toByteArray();
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static void fill(EditingStationMenu m, ItemStack card) {
		m.getSlot(3).set(card);
		m.getSlot(0).set(new ItemStack(Items.PAPER, 64));
		m.getSlot(1).set(new ItemStack(Items.STONE, 64));
		m.broadcastChanges();
	}

	private void openStation(String who, BlockPos pos) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s, who);
			p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, pl) -> new EditingStationMenu(id, inv,
					net.minecraft.world.inventory.ContainerLevelAccess.create(Worlds.of(p), pos)), Component.translatable("container.realcamera.editing_station")));
		});
	}

	private static ItemStack body(ItemStack card) {
		ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
		PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card));
		return body;
	}

	private static int photos(ItemStack camera) {
		ItemStack card = PhotoMode.loadoutCard(camera);
		return card.isEmpty() ? -1 : MemoryCard.photos(card).size();
	}

	private void serverCheck(String what, java.util.function.Predicate<MinecraftServer> ok) {
		boolean good = server.computeOnServer(ok::test);
		check(what, () -> good);
	}

	private long time() {
		return server.computeOnServer(s -> s.overworld().getGameTime());
	}

	private void give(String who, ItemStack stack) {
		server.runOnServer(s -> player(s, who).setItemInHand(InteractionHand.MAIN_HAND, stack.copy()));
		ctx.waitTicks(5);
	}

	private void tp(String who, int x, int y, int z, int yaw, int pitch) {
		server.runCommand("tp " + who + " " + (x + 0.5) + " " + y + " " + (z + 0.5) + " " + yaw + " " + pitch);
		ctx.waitTicks(5);
	}

	private String hostName() {
		return ctx.computeOnClient(mc -> mc.player.getScoreboardName());
	}

	private ServerPlayer host(MinecraftServer s) {
		for (ServerPlayer p : s.getPlayerList().getPlayers()) {
			if (!p.getScoreboardName().equals(guest)) {
				return p;
			}
		}
		throw new IllegalStateException("no host");
	}

	private static ServerPlayer player(MinecraftServer s, String name) {
		ServerPlayer p = s.getPlayerList().getPlayerByName(name);
		if (p == null) {
			throw new IllegalStateException(name + " is not in the world");
		}
		return p;
	}

	// ---- taking turns ----

	private void turn(String mine, String theirs) {
		put(mine, "");
		await(theirs, 120);
	}

	private void put(String name, String text) {
		try {
			Path part = DIR.resolve(name + ".part");
			Files.writeString(part, text);
			Files.move(part, DIR.resolve(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static String read(String name) {
		try {
			return Files.readString(DIR.resolve(name));
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	/** Until the other game has written this; the game runs on meanwhile. */
	private String await(String name, int seconds) {
		long end = System.nanoTime() + seconds * 1_000_000_000L;
		while (!Files.exists(DIR.resolve(name))) {
			if (Files.exists(DIR.resolve("failed")) || (other != null && !other.isAlive()) || System.nanoTime() > end) {
				throw new AssertionError("the other game did not get to " + name + (Files.exists(DIR.resolve("failed")) ? ": " + read("failed")
						: other != null && !other.isAlive() ? ": it ended" : " in " + seconds + " s"));
			}
			ctx.waitTicks(1);
		}
		return read(name);
	}

	/** This game's own command line again, as Player1 in another game folder. (The environment goes along: old Forge reads its mods from it.) */
	private void startGuest() {
		try {
			Process ask = new ProcessBuilder("powershell", "-NoProfile", "-Command",
					"(Get-CimInstance Win32_Process -Filter 'ProcessId=" + ProcessHandle.current().pid() + "').CommandLine").start();
			ask.getOutputStream().close();
			String line = new String(ask.getInputStream().readAllBytes(), java.nio.charset.Charset.defaultCharset()).trim();
			List<String> args = new ArrayList<>();
			StringBuilder arg = new StringBuilder();
			boolean quoted = false, any = false;
			for (int i = 0; i < line.length(); i++) {
				char c = line.charAt(i);
				if (c == '\\' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
					arg.append('"');
					i++;
				} else if (c == '"') {
					quoted = !quoted;
					any = true;
				} else if (c == ' ' && !quoted) {
					if (any || arg.length() > 0) {
						args.add(arg.toString());
					}
					arg.setLength(0);
					any = false;
				} else {
					arg.append(c);
				}
			}
			if (any || arg.length() > 0) {
				args.add(arg.toString());
			}
			Path here = Path.of("").toAbsolutePath(), there = Path.of(System.getenv("RDC_MP_GUEST"));
			boolean named = false;
			for (int i = 0; i < args.size(); i++) {
				String a = args.get(i);
				if (a.equals("--username")) {
					args.set(i + 1, "Player1");
					named = true;
				} else if (a.startsWith("@") && Files.isRegularFile(Path.of(a.substring(1))) && Files.readString(Path.of(a.substring(1))).contains("Player0")) {
					Path copy = DIR.resolve("args" + i + ".txt");   // NeoForge's dev runs keep the game's arguments in a file
					Files.writeString(copy, Files.readString(Path.of(a.substring(1))).replace("Player0", "Player1"));
					args.set(i, "@" + copy);
					named = true;
				} else if (a.equals("--gameDir")) {
					args.set(i + 1, there.toString());
				}
			}
			if (!named) {
				args.add("--username");
				args.add("Player1");
			}
			Files.writeString(DIR.resolve("guest_args.txt"), String.join("\n", args));
			ProcessBuilder b = new ProcessBuilder(args).directory(there.toFile()).redirectErrorStream(true).redirectOutput(DIR.resolve("guest.log").toFile());
			b.environment().put("RDC_MP", "guest");
			other = b.start();
			Runtime.getRuntime().addShutdownHook(new Thread(() -> other.destroyForcibly()));
			note("guest started from " + here.getFileName());
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}
}
