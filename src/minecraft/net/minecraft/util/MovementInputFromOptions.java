package net.minecraft.util;

import net.minecraft.client.Freecam;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.math.MathHelper;

public class MovementInputFromOptions extends MovementInput
{
    private final GameSettings gameSettings;

    public MovementInputFromOptions(GameSettings gameSettingsIn)
    {
        this.gameSettings = gameSettingsIn;
    }

    public void updatePlayerMoveState()
    {
        this.moveStrafe = 0.0F;
        this.moveForward = 0.0F;

        if (this.gameSettings.keyBindForward.isKeyDown())
        {
            ++this.moveForward;
            this.forwardKeyDown = true;
        }
        else
        {
            this.forwardKeyDown = false;
        }

        if (this.gameSettings.keyBindBack.isKeyDown())
        {
            --this.moveForward;
            this.backKeyDown = true;
        }
        else
        {
            this.backKeyDown = false;
        }

        if (this.gameSettings.keyBindLeft.isKeyDown())
        {
            ++this.moveStrafe;
            this.leftKeyDown = true;
        }
        else
        {
            this.leftKeyDown = false;
        }

        if (this.gameSettings.keyBindRight.isKeyDown())
        {
            --this.moveStrafe;
            this.rightKeyDown = true;
        }
        else
        {
            this.rightKeyDown = false;
        }

        float padForward = net.minecraft.client.controller.ControllerSupport.moveForward();
        float padStrafe = net.minecraft.client.controller.ControllerSupport.moveStrafe();

        if (padForward != 0.0F || padStrafe != 0.0F)
        {
            this.moveForward = MathHelper.clamp_float(this.moveForward + padForward, -1.0F, 1.0F);
            this.moveStrafe = MathHelper.clamp_float(this.moveStrafe + padStrafe, -1.0F, 1.0F);
            this.forwardKeyDown |= padForward > 0.5F;
            this.backKeyDown |= padForward < -0.5F;
            this.leftKeyDown |= padStrafe > 0.5F;
            this.rightKeyDown |= padStrafe < -0.5F;
        }

        this.jump = this.gameSettings.keyBindJump.isKeyDown();
        this.sneak = this.gameSettings.keyBindSneak.isKeyDown();

        if (this.sneak)
        {
            this.moveStrafe = (float)((double)this.moveStrafe * 0.3D);
            this.moveForward = (float)((double)this.moveForward * 0.3D);
            if (Freecam.isActive())
            {
                this.moveStrafe = 0.0F;
                this.moveForward = 0.0F;
                this.jump = false;
                this.sneak = false;
                this.forwardKeyDown = false;
                this.backKeyDown = false;
                this.leftKeyDown = false;
                this.rightKeyDown = false;
            }
        }
    }
}
