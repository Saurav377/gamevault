
using System.ComponentModel.DataAnnotations;
using Microsoft.EntityFrameworkCore;

namespace GameVault.Models;

[Index(nameof(RawgId), IsUnique = true)]
public class Game
{
    public int Id { get; set; }

    // ID from the RAWG API
    public int RawgId { get; set; }

    [Required]
    [MaxLength(200)]
    public string Name { get; set; } = string.Empty;

    public string? Description { get; set; }

    public string? PosterUrl { get; set; }

    public DateTime? ReleaseDate { get; set; }

    public int? MetacriticScore { get; set; }

    public double? PublicRating { get; set; }

    public string? Genres { get; set; }

    public string? Developer { get; set; }

    public string? Publisher { get; set; }

    // Personal collection record
    public MyGame? MyGame { get; set; }
}
