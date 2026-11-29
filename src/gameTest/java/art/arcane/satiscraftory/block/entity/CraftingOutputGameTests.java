package art.arcane.satiscraftory.block.entity;

import art.arcane.satiscraftory.Satiscraftory;
import art.arcane.satiscraftory.block.ConveyorBlock;
import art.arcane.satiscraftory.block.CraftingMachineBlock;
import art.arcane.satiscraftory.data.route.BeltRouteMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(Satiscraftory.MODID)
@PrefixGameTestTemplate(false)
public final class CraftingOutputGameTests {
    private static final String TEMPLATE = "crafting_output_test";

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void constructorDeliversAllThreeDoors(GameTestHelper helper) {
        checkOutput(helper, Satiscraftory.CONSTRUCTOR.get(), 6, 3, 0, true, false);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void fullStackDeliversThirtyDoorsAndLeavesFourPlanks(GameTestHelper helper) {
        checkOutput(helper, Satiscraftory.CONSTRUCTOR.get(), 64, 30, 4, true, false);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void pendingDoorBatchSurvivesReloadAndBeltPulls(GameTestHelper helper) {
        checkOutput(helper, Satiscraftory.CONSTRUCTOR.get(), 6, 3, 0, true, true);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void assemblerDeliversAllThreeDoors(GameTestHelper helper) {
        checkOutput(helper, Satiscraftory.ASSEMBLER.get(), 6, 3, 0, true, false);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void manufacturerDeliversAllThreeDoors(GameTestHelper helper) {
        checkOutput(helper, Satiscraftory.MANUFACTURER.get(), 6, 3, 0, true, false);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void directChestOutputPreservesTheFullBatch(GameTestHelper helper) {
        checkOutput(helper, Satiscraftory.CONSTRUCTOR.get(), 64, 30, 4, false, false);
    }

    @GameTest(template = TEMPLATE)
    public static void manufacturerPickaxeTemplateSkipsUnrelatedCustomRecipes(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Satiscraftory.MANUFACTURER.get().defaultBlockState()
                .setValue(CraftingMachineBlock.OUTPUT_FACING, Direction.EAST));
        level.setBlockAndUpdate(pos.east(), Blocks.CHEST.defaultBlockState());
        var manufacturer = (ManufacturerBlockEntity) level.getBlockEntity(pos);
        var manager = level.getRecipeManager();
        List<Recipe<?>> original = List.copyOf(manager.getRecipes());
        List<Recipe<?>> recipes = new ArrayList<>(original);
        recipes.add(new ProbeRecipe("unrelated_custom_recipe", new ItemStack(Items.TORCH), NonNullList.create()) {
            @Override
            public NonNullList<Ingredient> getIngredients() {
                throw new AssertionError("Pickaxe discovery must skip ingredients for unrelated outputs");
            }
        });
        manager.replaceRecipes(recipes);
        try {
            // The JEI handler's server packet calls the same template setter.
            manufacturer.setTemplate(new ItemStack(Items.IRON_PICKAXE));
            helper.assertTrue(manufacturer.template().is(Items.IRON_PICKAXE)
                    && ResourceLocation.withDefaultNamespace("iron_pickaxe").equals(manufacturer.recipeId()),
                    "A pickaxe template selects the corresponding recipe");
            helper.assertTrue(manufacturer.inputInventory().insertItem(0, new ItemStack(Items.IRON_INGOT, 3), false).isEmpty()
                    && manufacturer.inputInventory().insertItem(1, new ItemStack(Items.STICK, 2), false).isEmpty(),
                    "A Manufacturer accepts the pickaxe ingredients");
            manufacturer.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(AssertionError::new)
                    .receiveEnergy(manufacturer.spec().energyCapacity(), false);
            var chest = (ChestBlockEntity) level.getBlockEntity(pos.east());
            helper.assertTrue(chest.countItem(Items.IRON_PICKAXE) == 1, "The selected pickaxe recipe crafts and delivers a tool");

            level.setBlockAndUpdate(pos.west(), Satiscraftory.ASSEMBLER.get().defaultBlockState());
            var assembler = (AssemblerBlockEntity) level.getBlockEntity(pos.west());
            var player = helper.makeMockPlayer();
            helper.assertTrue(assembler.createMenu(7, player.getInventory(), player).slots.size() == 38,
                    "An Assembler menu can be created after the Manufacturer template update");
        } finally {
            manager.replaceRecipes(original);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void manufacturerBoundsSearchForComplexCustomRecipe(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        List<Recipe<?>> original = List.copyOf(manager.getRecipes());
        List<Recipe<?>> recipes = new ArrayList<>(original);
        Ingredient alternatives = Ingredient.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.SPRUCE_PLANKS,
                Items.ACACIA_PLANKS, Items.DARK_OAK_PLANKS, Items.JUNGLE_PLANKS, Items.WARPED_PLANKS, Items.CRIMSON_PLANKS);
        var probe = new ProbeRecipe("impossible_pickaxe", new ItemStack(Items.IRON_PICKAXE),
                NonNullList.withSize(9, alternatives));
        recipes.add(probe);
        manager.replaceRecipes(recipes);
        try {
            BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
            level.setBlockAndUpdate(pos, Satiscraftory.MANUFACTURER.get().defaultBlockState());
            var manufacturer = (ManufacturerBlockEntity) level.getBlockEntity(pos);
            manufacturer.setTemplate(new ItemStack(Items.IRON_PICKAXE));
            helper.assertTrue(probe.checks > 0, "Custom recipes that advertise the requested output are searched");
            helper.assertTrue(ResourceLocation.withDefaultNamespace("iron_pickaxe").equals(manufacturer.recipeId()),
                    "An expensive rejected recipe does not stop discovery of a usable pickaxe recipe");
        } finally {
            manager.replaceRecipes(original);
        }
        helper.succeed();
    }

    private static class ProbeRecipe extends CustomRecipe {
        private final ItemStack output;
        private final NonNullList<Ingredient> ingredients;
        private int checks;

        private ProbeRecipe(String name, ItemStack output, NonNullList<Ingredient> ingredients) {
            super(ResourceLocation.fromNamespaceAndPath(Satiscraftory.MODID, name), CraftingBookCategory.MISC);
            this.output = output;
            this.ingredients = ingredients;
        }

        @Override
        public NonNullList<Ingredient> getIngredients() {
            return ingredients;
        }

        @Override
        public ItemStack getResultItem(RegistryAccess registries) {
            return output;
        }

        @Override
        public boolean matches(CraftingContainer grid, Level level) {
            if (++checks > 4_096) {
                throw new AssertionError("Recipe search kept enumerating rejected grids");
            }
            return false;
        }

        @Override
        public ItemStack assemble(CraftingContainer grid, RegistryAccess registries) {
            return output.copy();
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width >= 3 && height >= 3;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            // Probe recipes are installed in the test recipe manager and never serialized.
            return RecipeSerializer.SHAPELESS_RECIPE;
        }
    }

    private static void checkOutput(GameTestHelper helper, Block machineBlock, int planks, int doors,
            int remainingPlanks, boolean useBelt, boolean reload) {
        var level = helper.getLevel();
        BlockPos machinePos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos beltPos = machinePos.east();
        BlockPos chestPos = machinePos.east(useBelt ? 4 : 1);
        level.setBlockAndUpdate(machinePos, machineBlock.defaultBlockState()
                .setValue(CraftingMachineBlock.OUTPUT_FACING, Direction.EAST));
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        if (useBelt) {
            level.setBlockAndUpdate(beltPos, Satiscraftory.CONVEYOR_6.get().defaultBlockState()
                    .setValue(ConveyorBlock.FACING, Direction.EAST));
            var belt = (ConveyorBlockEntity) level.getBlockEntity(beltPos);
            belt.setEndData(machinePos.east(3), Direction.EAST, BeltRouteMode.STRAIGHT);
        }
        var machine = (CraftingMachineBlockEntity) level.getBlockEntity(machinePos);
        var chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
        machine.setTemplate(new ItemStack(Items.OAK_DOOR));
        helper.assertTrue(machine.inputInventory().insertItem(0, new ItemStack(Items.OAK_PLANKS, planks), false).isEmpty(),
                "All test ingredients enter the machine");
        var power = machine.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(AssertionError::new);
        power.receiveEnergy(machine.spec().energyCapacity(), false);
        if (reload) {
            machine.load(machine.saveWithoutMetadata());
        }
        helper.onEachTick(() -> power.receiveEnergy(machine.spec().energyCapacity(), false));
        helper.runAfterDelay(150, () -> {
            helper.assertTrue(chest.countItem(Items.OAK_DOOR) == doors,
                    "Expected " + doors + " doors, received " + chest.countItem(Items.OAK_DOOR));
            ItemStack remaining = machine.inputInventory().getStackInSlot(0);
            helper.assertTrue(remaining.getCount() == remainingPlanks,
                    "Expected " + remainingPlanks + " leftover planks, received " + remaining.getCount());
            helper.assertTrue(remaining.isEmpty() || remaining.is(Items.OAK_PLANKS), "Leftover ingredients keep their type");
            helper.assertTrue(machine.saveWithoutMetadata().getList("finished", 10).isEmpty(), "All paid outputs are delivered");
            helper.succeed();
        });
    }
}
