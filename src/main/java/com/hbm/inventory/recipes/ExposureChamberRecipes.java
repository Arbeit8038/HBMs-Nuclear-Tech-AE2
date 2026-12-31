package com.hbm.inventory.recipes;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonWriter;
import com.hbm.config.GeneralConfig;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.recipes.loader.SerializableRecipe;
import com.hbm.items.ItemEnums;
import com.hbm.items.ModItems;
import net.minecraft.item.ItemStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static com.hbm.inventory.OreDictManager.*;

public class ExposureChamberRecipes extends SerializableRecipe {

    public static List<ExposureChamberRecipe> recipes = new ArrayList<>();

    public static ExposureChamberRecipe getRecipe(ItemStack particle, ItemStack input) {
        for (ExposureChamberRecipe recipe : recipes)
            if (recipe.particle.matchesRecipe(particle, true) && recipe.ingredient.matchesRecipe(input, true)) return recipe;
        return null;
    }

    public static HashMap<Object, Object> getRecipes() {

        HashMap<Object, Object> recipes = new HashMap<Object, Object>();

        for (ExposureChamberRecipe recipe : ExposureChamberRecipes.recipes) {

            int craftsPerCapsule = Math.max(1, 8 / Math.max(1, recipe.particleCost));

            Object[] array = new Object[2];
            array[1] = recipe.particle;
            AStack stack = recipe.ingredient.copy();
            stack.stacksize = craftsPerCapsule;
            array[0] = stack;

            ItemStack output = recipe.output.copy();
            output.setCount(recipe.output.getCount() * craftsPerCapsule);

            recipes.put(array, output);
        }

        return recipes;
    }

    @Override
    public void registerDefaults() { //Must be even!
        recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_higgs), new OreDictStack(U.ingot()), new ItemStack(ModItems.ingot_schraranium), 1));
        recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_higgs), new OreDictStack(U238.ingot()), new ItemStack(ModItems.ingot_schrabidium), 2));
        recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_dark), new OreDictStack(PU.ingot()), new ItemStack(ModItems.ingot_euphemium), 2));
        if(GeneralConfig.enableExpensiveMode) {
            recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_sparkticle), new ComparableStack(ModItems.item_expensive, 1, ItemEnums.EnumExpensiveType.DEGENERATE_MATTER), new ItemStack(ModItems.ingot_dineutronium), 4));
        } else {
            recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_sparkticle), new OreDictStack(SBD.ingot()), new ItemStack(ModItems.ingot_dineutronium), 4));
        }
        recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_tachyon), new ComparableStack(ModItems.ingot_australium_lesser), new ItemStack(ModItems.ingot_verticium), 1));
        recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_muon), new ComparableStack(ModItems.ingot_australium_greater), new ItemStack(ModItems.ingot_weidanium), 1));
        recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_aschrab), new ComparableStack(ModItems.ingot_weidanium), new ItemStack(ModItems.ingot_reiium), 2));
        recipes.add(new ExposureChamberRecipe(new ComparableStack(ModItems.particle_strange), new ComparableStack(ModItems.ingot_reiium), new ItemStack(ModItems.ingot_stefantgesium), 4));
    }

    @Override
    public String getFileName() {
        return "hbmExposureChamber.json";
    }

    @Override
    public Object getRecipeObject() {
        return recipes;
    }

    @Override
    public void deleteRecipes() {
        recipes.clear();
    }

    @Override
    public void readRecipe(JsonElement recipe) {

        JsonObject obj = (JsonObject) recipe;

        AStack particle = readAStack(obj.get("particle").getAsJsonArray());
        AStack ingredient = readAStack(obj.get("ingredient").getAsJsonArray());
        ItemStack output = readItemStack(obj.get("output").getAsJsonArray());
        int cost = obj.has("cost") ? obj.get("cost").getAsInt() : 1;

        ExposureChamberRecipe rec = new ExposureChamberRecipe(particle, ingredient, output, cost);
        recipes.add(rec);
    }

    @Override
    public void writeRecipe(Object o, JsonWriter writer) throws IOException {
        ExposureChamberRecipe recipe = (ExposureChamberRecipe) o;

        writer.name("particle");
        writeAStack(recipe.particle, writer);
        writer.name("ingredient");
        writeAStack(recipe.ingredient, writer);
        writer.name("output");
        writeItemStack(recipe.output, writer);
        writer.name("cost");
        writer.value(recipe.particleCost);
    }

    public static class ExposureChamberRecipe {

        public AStack particle;
        public AStack ingredient;
        public ItemStack output;
        public int particleCost;

        public ExposureChamberRecipe(AStack particle, AStack ingredient, ItemStack output) {
            this(particle, ingredient, output, 1);
        }

        public ExposureChamberRecipe(AStack particle, AStack ingredient, ItemStack output, int particleCost) {
            this.particle = particle;
            this.ingredient = ingredient;
            this.output = output;
            this.particleCost = particleCost;
        }
    }
}