
using GameVault.Models;
using Microsoft.EntityFrameworkCore;

namespace GameVault.Data;

public class ApplicationDbContext : DbContext
{
    public ApplicationDbContext(DbContextOptions<ApplicationDbContext> options)
        : base(options)
    {
    }

    public DbSet<Game> Games { get; set; }

    public DbSet<MyGame> MyGames { get; set; }

    protected override void OnModelCreating(ModelBuilder modelBuilder)
    {
        base.OnModelCreating(modelBuilder);

        modelBuilder.Entity<Game>()
            .HasOne(g => g.MyGame)
            .WithOne(m => m.Game)
            .HasForeignKey<MyGame>(m => m.GameId)
            .OnDelete(DeleteBehavior.Cascade);
    }
}
