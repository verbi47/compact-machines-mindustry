package cf;

import mindustry.game.Objectives.*;
import arc.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.game.EventType.*;
import mindustry.mod.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.defense.*;

import static mindustry.type.ItemStack.*;

public class CompactMachinesMod extends Mod {

    public static Block cubeSmall, cubeMedium, cubeLarge, cubeQuantum;
    public static Block portInput, portOutput, spatialWall;

    public CompactMachinesMod() {
        Events.on(ClientLoadEvent.class, e -> {
            Log.info("[Compact Machines] Мод загружен!");
        });
    }

    @Override
    public void loadContent() {
        RoomManager.init();

        spatialWall = new Wall("spatial-wall") {
            {
                health = 1000000;
                breakable = false;
                targetable = false;
                buildVisibility = mindustry.world.meta.BuildVisibility.sandboxOnly;
            }
        };

        portInput = new SpatialPortBlock("spatial-input-port", true) {
            {
                requirements(Category.distribution, with(Items.copper, 25, Items.graphite, 15));
            }
        };

        portOutput = new SpatialPortBlock("spatial-output-port", false) {
            {
                requirements(Category.distribution, with(Items.copper, 25, Items.graphite, 15));
            }
        };

        cubeSmall = new CompactCubeBlock("compact-cube-small", 6) {
            {
                requirements(Category.effect, with(Items.copper, 50, Items.graphite, 25));
                size = 1;
            }
        };

        cubeMedium = new CompactCubeBlock("compact-cube-medium", 10) {
            {
                requirements(Category.effect, with(Items.titanium, 100, Items.silicon, 80, Items.graphite, 50));
                size = 2;
            }
        };

        cubeLarge = new CompactCubeBlock("compact-cube-large", 15) {
            {
                requirements(Category.effect, with(Items.thorium, 150, Items.plastanium, 100, Items.silicon, 120));
                size = 3;
            }
        };

        cubeQuantum = new CompactCubeBlock("compact-cube-quantum", 22) {
            {
                requirements(Category.effect, with(Items.phaseFabric, 120, Items.surgeAlloy, 100, Items.thorium, 200));
                size = 4;
            }
        };

        // Прикрепляем ветку прямо к Графитовому прессу на Серпуло
        TechTree.TechNode pressNode = TechTree.all.find(t -> t.content == Blocks.graphitePress);
        if (pressNode != null) {
            // Левый столбец: Порт ввода -> Порт вывода (открываются после изучения графита)
            TechTree.TechNode inPortNode = new TechTree.TechNode(pressNode, portInput,
                    portInput.researchRequirements());
            inPortNode.objectives.add(new Research(Items.graphite));

            TechTree.TechNode outPortNode = new TechTree.TechNode(inPortNode, portOutput,
                    portOutput.researchRequirements());
            outPortNode.objectives.add(new Research(Items.graphite));

            // Правый столбец: Малый -> Средний -> Большой -> Квантовый куб
            TechTree.TechNode smallNode = new TechTree.TechNode(pressNode, cubeSmall, cubeSmall.researchRequirements());
            smallNode.objectives.add(new Research(Items.graphite));

            TechTree.TechNode mediumNode = new TechTree.TechNode(smallNode, cubeMedium,
                    cubeMedium.researchRequirements());
            mediumNode.objectives.addAll(new Research(Items.titanium), new Research(Items.silicon));

            TechTree.TechNode largeNode = new TechTree.TechNode(mediumNode, cubeLarge,
                    cubeLarge.researchRequirements());
            largeNode.objectives.addAll(new Research(Items.thorium), new Research(Items.plastanium));

            TechTree.TechNode quantumNode = new TechTree.TechNode(largeNode, cubeQuantum,
                    cubeQuantum.researchRequirements());
            quantumNode.objectives.addAll(new Research(Items.phaseFabric), new Research(Items.surgeAlloy));
        }

    }
}
