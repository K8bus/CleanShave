package com.k8bus.cleanshave;

import net.minecraftforge.fml.common.Mod;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(CleanShave.MOD_ID)
public class CleanShave {
	public static final String MOD_ID = "cleanshave";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public CleanShave() {
		LOGGER.info("CleanShave initialized.");
	}
}
