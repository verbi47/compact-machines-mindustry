package cf;

import arc.*;
import arc.math.*;
import arc.math.geom.*;
import arc.struct.*;
import mindustry.*;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.world.*;
import mindustry.world.blocks.defense.*;
import mindustry.world.blocks.defense.turrets.*;

public class RoomManager {
    public static final Seq<RoomData> rooms = new Seq<>();
    private static int nextSlotIndex = 0;
    private static RoomData currentPlayerRoom = null;

    public static class RoomData {
        public CompactCubeBlock.CompactCubeBuild ownerCube;
        public int minX, minY, maxX, maxY;
        public int roomSize;

        public RoomData(CompactCubeBlock.CompactCubeBuild cube, int minX, int minY, int size) {
            this.ownerCube = cube;
            this.minX = minX;
            this.minY = minY;
            this.roomSize = size;
            this.maxX = minX + size - 1;
            this.maxY = minY + size - 1;
        }

        public boolean containsTile(int tx, int ty) {
            return tx >= minX && tx <= maxX && ty >= minY && ty <= maxY;
        }

        public boolean containsWorldPos(float wx, float wy) {
            float pad = 4f;
            return wx >= (minX * Vars.tilesize) - pad &&
                    wx <= ((maxX + 1) * Vars.tilesize) + pad &&
                    wy >= (minY * Vars.tilesize) - pad &&
                    wy <= ((maxY + 1) * Vars.tilesize) + pad;
        }

        /**
         * Проверяет, стоит ли тайл (tx, ty) у стены комнаты (и НЕ в угловой «серой»
         * клетке).
         * Возвращает сторону: 0 = Право, 1 = Верх, 2 = Лево, 3 = Низ, или -1 если
         * ставить порт нельзя.
         */
        public int getWallSideForPort(int tx, int ty) {
            boolean onLeft = (tx == minX);
            boolean onRight = (tx == maxX);
            boolean onBottom = (ty == minY);
            boolean onTop = (ty == maxY);

            // Угловые клетки комнаты (серые зоны) запрещены для портов
            if ((onLeft || onRight) && (onBottom || onTop))
                return -1;

            if (onRight)
                return 0;
            if (onTop)
                return 1;
            if (onLeft)
                return 2;
            if (onBottom)
                return 3;
            return -1;
        }

        /**
         * Находит внешний тайл снаружи куба, к которому подключается порт со стороны
         * side.
         */
        public Tile getMappedOutsideTile(int portX, int portY, int side) {
            if (ownerCube == null || !ownerCube.isValid())
                return null;
            int cubeSize = ownerCube.block.size;
            // Левый нижний тайл куба
            int cMinX = ownerCube.tile.x - (cubeSize - 1) / 2;
            int cMinY = ownerCube.tile.y - (cubeSize - 1) / 2;

            // Пропорционально переносим позицию вдоль стены на грань куба (1..roomSize-2 ->
            // 0..cubeSize-1)
            int usableLen = Math.max(1, roomSize - 2);
            if (side == 0 || side == 2) {
                int relY = Mathf.clamp(portY - minY - 1, 0, usableLen - 1);
                int offset = (relY * cubeSize) / usableLen;
                int targetX = (side == 0) ? (cMinX + cubeSize) : (cMinX - 1);
                return Vars.world.tile(targetX, cMinY + offset);
            } else {
                int relX = Mathf.clamp(portX - minX - 1, 0, usableLen - 1);
                int offset = (relX * cubeSize) / usableLen;
                int targetY = (side == 1) ? (cMinY + cubeSize) : (cMinY - 1);
                return Vars.world.tile(cMinX + offset, targetY);
            }
        }
    }

    public static void init() {
        Events.on(WorldLoadEvent.class, e -> {
            rooms.clear();
            nextSlotIndex = 0;
            currentPlayerRoom = null;
        });

        Events.run(Trigger.update, () -> {
            if (Vars.state.isGame() && Vars.player != null && Vars.player.unit() != null) {
                Unit u = Vars.player.unit();
                RoomData activeRoom = getRoomAtWorldPos(u.x, u.y);
                if (activeRoom == null && currentPlayerRoom != null) {
                    teleportOut(u, currentPlayerRoom);
                }
            }
        });

        Events.on(BlockBuildBeginEvent.class, e -> {
            if (e.tile == null || e.unit == null)
                return;
            RoomData room = getRoomAtTile(e.tile.x, e.tile.y);
            if (room != null) {
                Block target = e.tile.build instanceof mindustry.world.blocks.ConstructBlock.ConstructBuild
                        ? ((mindustry.world.blocks.ConstructBlock.ConstructBuild) e.tile.build).current
                        : e.tile.block();

                if (isForbiddenInside(target)) {
                    e.tile.remove();
                    if (e.unit.isPlayer()) {
                        Vars.ui.showInfoToast("[scarlet]Нельзя строить стены, турели и кубы внутри комнаты!", 2.5f);
                    }
                }
            }
        });
    }

    public static boolean isForbiddenInside(Block b) {
        if (b == null)
            return false;
        return (b instanceof Turret) || (b instanceof Wall && b != CompactMachinesMod.spatialWall)
                || (b instanceof CompactCubeBlock);
    }

    public static RoomData allocateRoom(CompactCubeBlock.CompactCubeBuild cube, int size) {
        int margin = 2;
        int totalSpan = size + margin * 2;
        int baseX = Math.max(10, Vars.world.width() - totalSpan - 2);
        int baseY = 4 + nextSlotIndex * 26;
        nextSlotIndex++;

        if (baseY + totalSpan >= Vars.world.height()) {
            Vars.ui.showInfoToast("[scarlet]На этой карте закончилось место для новых комнат!", 3f);
            return null;
        }

        int minX = baseX + margin;
        int minY = baseY + margin;

        for (int x = minX - 1; x <= minX + size; x++) {
            for (int y = minY - 1; y <= minY + size; y++) {
                Tile t = Vars.world.tile(x, y);
                if (t == null)
                    continue;
                boolean isBorder = (x == minX - 1 || x == minX + size || y == minY - 1 || y == minY + size);
                if (isBorder) {
                    // Нейтральная команда Team.derelict, чтобы враги снаружи не агрились на стены
                    // комнаты
                    t.setBlock(CompactMachinesMod.spatialWall, Team.derelict);
                } else {
                    t.remove();
                    t.setFloor((mindustry.world.blocks.environment.Floor) Blocks.darkPanel6);
                }
            }
        }

        RoomData data = new RoomData(cube, minX, minY, size);
        rooms.add(data);
        return data;
    }

    public static void teleportIn(Unit unit, RoomData room) {
        if (unit == null || room == null)
            return;
        float cx = (room.minX + room.roomSize / 2f) * Vars.tilesize;
        float cy = (room.minY + room.roomSize / 2f) * Vars.tilesize;
        unit.set(cx, cy);
        unit.vel.setZero();
        currentPlayerRoom = room;
        Vars.ui.showInfoToast(
                "[accent]Вход в куб (" + room.roomSize + "x" + room.roomSize + "). Вылетите за стену для выхода.",
                2.5f);
    }

    public static void teleportOut(Unit unit, RoomData room) {
        currentPlayerRoom = null;
        if (room.ownerCube != null && room.ownerCube.isValid()) {
            unit.set(room.ownerCube.x, room.ownerCube.y);
            unit.vel.setZero();
            Vars.ui.showInfoToast("[accent]Выход из пространственного куба", 1.5f);
        }
    }

    public static RoomData getRoomAtTile(int tx, int ty) {
        for (RoomData r : rooms) {
            if (r.containsTile(tx, ty))
                return r;
        }
        return null;
    }

    public static RoomData getRoomAtWorldPos(float wx, float wy) {
        for (RoomData r : rooms) {
            if (r.containsWorldPos(wx, wy))
                return r;
        }
        return null;
    }
}
