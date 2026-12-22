
using System.ComponentModel.DataAnnotations;
using Microsoft.EntityFrameworkCore;

namespace GameVault.Models;

[Index(nameof(GameId), IsUnique = true)]
public class MyGame
{
    public int Id { get; set; }

    // Reference to the game
    public int GameId { get; set; }

    public Game Game { get; set; } = null!;

    // Your personal information
    [Range(0, 10)]
    public decimal? MyRating { get; set; }

    [Range(0, 100)]
    public int CompletionPercentage { get; set; }

    public string? Platform { get; set; }

    public DateTime? DateCompleted { get; set; }

    public string? PersonalNotes { get; set; }

    public DateTime DateAdded { get; set; } = DateTime.UtcNow;
}
